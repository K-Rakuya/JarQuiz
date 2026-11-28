package com.jarquiz.web;

import com.jarquiz.account.AccountStore;
import com.jarquiz.account.HostAccount;
import com.jarquiz.live.RoomHub;
import com.jarquiz.quiz.QuizLibrary;
import com.jarquiz.report.ReportArchive;
import com.jarquiz.storage.Database;
import jakarta.servlet.MultipartConfigElement;
import org.apache.catalina.Context;
import org.apache.catalina.LifecycleException;
import org.apache.catalina.Wrapper;
import org.apache.catalina.startup.Tomcat;
import org.apache.tomcat.util.scan.StandardJarScanner;

import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.util.Comparator;
import java.util.stream.Stream;

public final class JarQuizServer implements AutoCloseable {
    private final Database database;
    private final RoomHub roomHub;
    private final Tomcat tomcat;
    private final Path tomcatBaseDir;
    private final int port;

    private JarQuizServer(Database database, RoomHub roomHub, Tomcat tomcat, Path tomcatBaseDir, int port) {
        this.database = database;
        this.roomHub = roomHub;
        this.tomcat = tomcat;
        this.tomcatBaseDir = tomcatBaseDir;
        this.port = port;
    }

    public static void main(String[] args) {
        int port = parseIntOrDefault(readArgOrEnv(args, "--port=", "PORT"), 8080);
        String dbRaw = readArgOrEnv(args, "--db=", "JARQUIZ_DB");
        Path dbPath = Path.of(dbRaw == null || dbRaw.isBlank() ? "./data/jarquiz.db" : dbRaw);

        JarQuizServer server = start(port, dbPath);
        Runtime.getRuntime().addShutdownHook(new Thread(server::stop, "jarquiz-shutdown"));
        System.out.println("JarQuiz đang chạy tại http://localhost:" + server.getPort());
        server.await();
    }

    public static JarQuizServer start(int port, Path dbPath) {
        Database database = Database.open(dbPath);
        AccountStore accountStore = new AccountStore(database);
        QuizLibrary quizLibrary = new QuizLibrary(database);
        ReportArchive reportArchive = new ReportArchive(database);
        RoomHub roomHub = new RoomHub(Clock.systemUTC(), reportArchive::saveCompletedRoom);

        HostAccount demoHost = accountStore.ensureDefaultHost();
        quizLibrary.seedSampleQuizIfEmpty(demoHost.id());

        Path webappDir = resolveWebappDir();
        Path tomcatBaseDir = null;
        try {
            tomcatBaseDir = Files.createTempDirectory("jarquiz-tomcat-");
            Tomcat tomcat = new Tomcat();
            tomcat.setBaseDir(tomcatBaseDir.toAbsolutePath().toString());
            tomcat.setPort(port);
            tomcat.getConnector();

            Context ctx = tomcat.addWebapp("", webappDir.toAbsolutePath().toString());
            if (ctx.getJarScanner() instanceof StandardJarScanner scanner) {
                scanner.setScanManifest(false);
            }

            Tomcat.addServlet(ctx, "homeServlet", new HomeServlet());
            ctx.addServletMappingDecoded("", "homeServlet");

            Tomcat.addServlet(ctx, "authServlet", new AuthServlet(accountStore));
            ctx.addServletMappingDecoded("/login", "authServlet");
            ctx.addServletMappingDecoded("/register", "authServlet");
            ctx.addServletMappingDecoded("/logout", "authServlet");

            Wrapper quizWrapper = Tomcat.addServlet(ctx, "quizServlet", new QuizServlet(quizLibrary));
            quizWrapper.setMultipartConfigElement(new MultipartConfigElement("", 1_048_576, 1_572_864, 1_048_576));
            ctx.addServletMappingDecoded("/host/dashboard", "quizServlet");
            ctx.addServletMappingDecoded("/host/quizzes/*", "quizServlet");

            Tomcat.addServlet(ctx, "hostRoomServlet", new HostRoomServlet(quizLibrary, roomHub));
            ctx.addServletMappingDecoded("/host/rooms/*", "hostRoomServlet");

            Tomcat.addServlet(ctx, "playServlet", new PlayServlet(roomHub));
            ctx.addServletMappingDecoded("/play", "playServlet");
            ctx.addServletMappingDecoded("/play/*", "playServlet");
            ctx.addServletMappingDecoded("/api/play/*", "playServlet");

            Wrapper eventWrapper = Tomcat.addServlet(ctx, "roomEventServlet", new RoomEventServlet(roomHub));
            eventWrapper.setAsyncSupported(true);
            ctx.addServletMappingDecoded("/api/rooms/*", "roomEventServlet");

            Tomcat.addServlet(ctx, "reportServlet", new ReportServlet(reportArchive));
            ctx.addServletMappingDecoded("/host/reports", "reportServlet");
            ctx.addServletMappingDecoded("/host/reports/*", "reportServlet");

            tomcat.start();
            int actualPort = tomcat.getConnector().getLocalPort();
            return new JarQuizServer(database, roomHub, tomcat, tomcatBaseDir, actualPort);
        } catch (Exception e) {
            roomHub.close();
            database.close();
            deleteDirQuietly(tomcatBaseDir);
            throw new IllegalStateException("Không thể khởi động JarQuizServer", e);
        }
    }

    public int getPort() {
        return port;
    }

    public void await() {
        tomcat.getServer().await();
    }

    public void stop() {
        roomHub.close();
        try {
            tomcat.stop();
            tomcat.destroy();
        } catch (LifecycleException ignored) {
        }
        database.close();
        deleteDirQuietly(tomcatBaseDir);
    }

    @Override
    public void close() {
        stop();
    }

    private static Path resolveWebappDir() {
        Path devPath = Path.of("src/main/webapp");
        if (Files.isDirectory(devPath)) {
            return devPath;
        }
        Path distPath = Path.of("webapp");
        if (Files.isDirectory(distPath)) {
            return distPath;
        }
        try {
            Path codeLocation = Path.of(JarQuizServer.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            Path parent = codeLocation.getParent();
            if (parent != null) {
                Path siblingWebapp = parent.resolveSibling("webapp");
                if (Files.isDirectory(siblingWebapp)) {
                    return siblingWebapp;
                }
            }
        } catch (URISyntaxException ignored) {
        }
        throw new IllegalStateException("Không tìm thấy thư mục webapp");
    }

    private static String readArgOrEnv(String[] args, String prefix, String envKey) {
        for (String arg : args) {
            if (arg.startsWith(prefix)) {
                return arg.substring(prefix.length());
            }
        }
        return System.getenv(envKey);
    }

    private static int parseIntOrDefault(String raw, int fallback) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        try {
            return Integer.parseInt(raw.trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private static void deleteDirQuietly(Path dir) {
        if (dir == null || !Files.exists(dir)) {
            return;
        }
        try (Stream<Path> walk = Files.walk(dir)) {
            walk.sorted(Comparator.reverseOrder()).forEach(path -> {
                try {
                    Files.deleteIfExists(path);
                } catch (IOException ignored) {
                }
            });
        } catch (IOException ignored) {
        }
    }
}

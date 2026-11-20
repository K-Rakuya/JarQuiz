package com.jarquiz.quiz;

import com.jarquiz.account.AccountStore;
import com.jarquiz.account.HostAccount;
import com.jarquiz.quiz.QuizDraft.OptionDraft;
import com.jarquiz.quiz.QuizDraft.QuestionDraft;
import com.jarquiz.storage.Database;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class QuizLibraryTest {
    @Test
    void savesUpdatesAndDeletesQuizAcrossAllThreeQuestionTypes(@TempDir Path dir) {
        try (Database db = Database.open(dir.resolve("quiz.db"))) {
            HostAccount host = new AccountStore(db).register("khoa", "Minh Khoa", "secret123");
            QuizLibrary library = new QuizLibrary(db);

            QuizDraft initial = new QuizDraft(
                null,
                "Đề kiểm tra Java",
                "Mô tả ban đầu",
                List.of(
                    new QuestionDraft(QuestionType.SINGLE_CHOICE, "1+1=?", 20, 1000,
                        List.of(new OptionDraft("2", true), new OptionDraft("3", false))),
                    new QuestionDraft(QuestionType.TRUE_FALSE, "Java chạy trên JVM?", 15, 1000,
                        List.of(new OptionDraft("Đúng", true), new OptionDraft("Sai", false))),
                    new QuestionDraft(QuestionType.MULTI_SELECT, "Số nguyên tố?", 30, 1500,
                        List.of(new OptionDraft("2", true), new OptionDraft("3", true), new OptionDraft("4", false)))
                )
            );

            Quiz created = library.save(host.id(), initial);
            assertEquals(3, created.questions().size());
            assertEquals(1, library.listByHost(host.id()).size());

            QuizDraft updatedDraft = new QuizDraft(
                created.id(),
                "Đề kiểm tra Java v2",
                "Đã cập nhật",
                List.of(initial.questions().get(0), initial.questions().get(2))
            );
            Quiz updated = library.save(host.id(), updatedDraft);
            assertEquals("Đề kiểm tra Java v2", updated.title());
            assertEquals(2, updated.questions().size());
            assertEquals(QuestionType.MULTI_SELECT, updated.questions().get(1).type());

            library.delete(created.id(), host.id());
            assertTrue(library.findByIdForHost(created.id(), host.id()).isEmpty());
        }
    }

    @Test
    void rejectsInvalidQuizDrafts(@TempDir Path dir) {
        try (Database db = Database.open(dir.resolve("quiz-invalid.db"))) {
            HostAccount host = new AccountStore(db).register("khoa2", "Minh Khoa", "secret123");
            QuizLibrary library = new QuizLibrary(db);

            List<OptionDraft> twoOptsOneTrue = List.of(new OptionDraft("A", true), new OptionDraft("B", false));
            List<OptionDraft> twoOptsTwoTrue = List.of(new OptionDraft("A", true), new OptionDraft("B", true));
            List<OptionDraft> twoOptsNoneTrue = List.of(new OptionDraft("A", false), new OptionDraft("B", false));
            List<OptionDraft> threeOptsOneTrue = List.of(new OptionDraft("A", true), new OptionDraft("B", false), new OptionDraft("C", false));

            assertThrows(QuizException.class, () -> library.save(host.id(), new QuizDraft(null, " ", "", List.of())));
            assertThrows(QuizException.class, () -> library.save(host.id(), new QuizDraft(null, "Ok", "", List.of(
                new QuestionDraft(QuestionType.SINGLE_CHOICE, "Q?", 4, 1000, twoOptsOneTrue)))));
            assertThrows(QuizException.class, () -> library.save(host.id(), new QuizDraft(null, "Ok", "", List.of(
                new QuestionDraft(QuestionType.SINGLE_CHOICE, "Q?", 20, 50, twoOptsOneTrue)))));
            assertThrows(QuizException.class, () -> library.save(host.id(), new QuizDraft(null, "Ok", "", List.of(
                new QuestionDraft(QuestionType.SINGLE_CHOICE, "Q?", 20, 1000, twoOptsTwoTrue)))));
            assertThrows(QuizException.class, () -> library.save(host.id(), new QuizDraft(null, "Ok", "", List.of(
                new QuestionDraft(QuestionType.TRUE_FALSE, "Q?", 20, 1000, threeOptsOneTrue)))));
            assertThrows(QuizException.class, () -> library.save(host.id(), new QuizDraft(null, "Ok", "", List.of(
                new QuestionDraft(QuestionType.MULTI_SELECT, "Q?", 20, 1000, twoOptsNoneTrue)))));
        }
    }

    @Test
    void isolatesQuizzesBetweenHosts(@TempDir Path dir) {
        try (Database db = Database.open(dir.resolve("quiz-iso.db"))) {
            AccountStore accounts = new AccountStore(db);
            HostAccount hostA = accounts.register("hosta", "Host A", "secret123");
            HostAccount hostB = accounts.register("hostb", "Host B", "secret123");
            QuizLibrary library = new QuizLibrary(db);

            QuizDraft draft = new QuizDraft(null, "Quiz A", "", List.of(
                new QuestionDraft(QuestionType.TRUE_FALSE, "Đúng?", 15, 1000,
                    List.of(new OptionDraft("Đúng", true), new OptionDraft("Sai", false)))
            ));
            Quiz saved = library.save(hostA.id(), draft);

            assertTrue(library.findByIdForHost(saved.id(), hostB.id()).isEmpty());
            assertThrows(QuizException.class, () -> library.delete(saved.id(), hostB.id()));
            assertThrows(QuizException.class, () -> library.save(hostB.id(),
                new QuizDraft(saved.id(), "Hijack", "", draft.questions())));
        }
    }

    @Test
    void seedsSixQuestionSampleQuizOnce(@TempDir Path dir) {
        try (Database db = Database.open(dir.resolve("quiz-seed.db"))) {
            HostAccount host = new AccountStore(db).ensureDefaultHost();
            QuizLibrary library = new QuizLibrary(db);

            library.seedSampleQuizIfEmpty(host.id());
            library.seedSampleQuizIfEmpty(host.id());

            List<QuizSummary> summaries = library.listByHost(host.id());
            assertEquals(1, summaries.size());
            assertEquals(6, summaries.get(0).questionCount());
        }
    }
}

package com.jarquiz.storage;

import java.sql.Connection;
import java.sql.SQLException;

@FunctionalInterface
public interface SqlVoidWork {
    void execute(Connection conn) throws SQLException;
}

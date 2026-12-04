package edu.course.dao;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/** 登录和选课共用的 PostgreSQL 连接与事务。 */
public final class Database {
    private static final ThreadLocal<Connection> CONNECTION = new ThreadLocal<>();

    public static <T> T transaction(boolean write, Supplier<T> work) {

        try (Connection jdbc=open()) {
            if (!write) {
                jdbc.setReadOnly(true);
                jdbc.setTransactionIsolation(Connection.TRANSACTION_REPEATABLE_READ);
            }
            jdbc.setAutoCommit(false);
            CONNECTION.set(jdbc);
            try {
                if (write) Jdbc.one("SELECT pg_advisory_xact_lock(1263424597,1)", row->true);
                Jdbc.execute("SET LOCAL search_path TO xuanke_servlet, pg_catalog");
                T result=work.get();
                jdbc.commit();
                return result;
            } catch (RuntimeException | SQLException error) {
                try { jdbc.rollback(); } catch (SQLException rollbackError) { error.addSuppressed(rollbackError); }
                throw error;
            } finally {
                CONNECTION.remove();
            }
        } catch (SQLException error) {
            throw new IllegalStateException("PostgreSQL 事务失败",error);
        }
    }
    static Connection open() throws SQLException {
        try { Class.forName("org.postgresql.Driver"); }
        catch (ClassNotFoundException e) { throw new IllegalStateException("缺少 JDBC 驱动"); }
        return DriverManager.getConnection(
            System.getenv("COURSE_DB_URL"),
            System.getenv().getOrDefault("COURSE_DB_USER","xuanke"),
            System.getenv().getOrDefault("COURSE_DB_PASSWORD",""));
    }

    @FunctionalInterface
    public interface RowMapper<T> {
        T read(ResultSet row) throws SQLException;
    }

    public static class Jdbc {
        protected static final String ORDER_ID=" ORDER BY (id ~ '^[0-9]+$'), length(id), id";

        protected static Array sqlArray(String type, Object[] values) throws SQLException {
            return CONNECTION.get().createArrayOf(type, values);
        }

        private static PreparedStatement prepare(String sql, Object... parameters) throws SQLException {
            PreparedStatement statement=CONNECTION.get().prepareStatement(sql);
            try {
                for (int index=0; index<parameters.length; index++) statement.setObject(index+1,parameters[index]);
                return statement;
            } catch (SQLException error) {
                try { statement.close(); } catch (SQLException closeError) { error.addSuppressed(closeError); }
                throw error;
            }
        }

        public static int execute(String sql,Object... parameters) {
            try (PreparedStatement statement=prepare(sql,parameters)) {
                return statement.executeUpdate();
            } catch (SQLException error) {
                throw new IllegalStateException("PostgreSQL 写入失败",error);
            }
        }

        protected static <T> List<T> query(String sql,RowMapper<T> mapper,Object... parameters) {
            try (PreparedStatement statement=prepare(sql,parameters); ResultSet rows=statement.executeQuery()) {
                List<T> result=new ArrayList<>();
                while (rows.next()) result.add(mapper.read(rows));
                return result;
            } catch (SQLException error) {
                throw new IllegalStateException("PostgreSQL 查询失败",error);
            }
        }

        public static <T> T one(String sql,RowMapper<T> mapper,Object... parameters) {
            List<T> rows=query(sql,mapper,parameters);
            return rows.isEmpty()?null:rows.get(0);
        }

        protected static long count(String sql,Object... parameters) {
            return one(sql,row->row.getLong(1),parameters);
        }

        protected static boolean exists(String sql,Object... parameters) {
            return one("SELECT EXISTS ("+sql+")",row->row.getBoolean(1),parameters);
        }
    }

}

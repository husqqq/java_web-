package edu.course.dao;

import edu.course.dao.Database.Jdbc;
import edu.course.dao.AcademicDao.User;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Objects;

/** DAO 层通过 JDBC 读写用户记录，登录时按用户名查询账号和密码哈希。 */
public final class UserDao extends Jdbc {
    private static final String SELECT="""
        SELECT account.*, COALESCE(major.name,'') AS major_name
        FROM users account LEFT JOIN majors major ON account.major_id=major.id
        """;
    private static final String ORDER_ACCOUNT=" ORDER BY (account.id ~ '^[0-9]+$'), length(account.id), account.id";

    public User find(String id) { return one(SELECT+" WHERE account.id=?",this::read,id); }
    public User findByUsername(String username) { return one(SELECT+" WHERE account.username=?",this::read,username); }
    public List<User> findAll() { return query(SELECT+ORDER_ACCOUNT,this::read); }
    public List<User> findTeachers() { return query(SELECT+" WHERE account.role='TEACHER'"+ORDER_ACCOUNT,this::read); }
    public long countRole(String role) { return count("SELECT COUNT(*) FROM users WHERE role=?",role); }
    public boolean usesCollege(String id) { return exists("SELECT 1 FROM users WHERE college_id=?",id); }
    public boolean usesMajor(String id) { return exists("SELECT 1 FROM users WHERE major_id=?",id); }
    public void insert(User user) {
        execute("""
            INSERT INTO users (id,username,password_hash,name,role,college_id,major_id,grade)
            VALUES (?,?,?,?,?,NULLIF(?,''),NULLIF(?,''),?)
            """,user.id,user.username,user.passwordHash,user.name,user.role,user.collegeId,user.majorId,user.grade);
    }
    private User read(ResultSet row) throws SQLException {
        User user=new User();
        user.id=row.getString("id");
        user.username=row.getString("username");
        user.passwordHash=row.getString("password_hash");
        user.name=row.getString("name");
        user.role=row.getString("role");
        user.collegeId=Objects.toString(row.getString("college_id"),"");
        user.majorId=Objects.toString(row.getString("major_id"),"");
        user.majorName=row.getString("major_name");
        user.grade=row.getInt("grade");
        return user;
    }
}

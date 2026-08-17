package com.fitai.mapper;

import com.fitai.entity.User;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface UserMapper {

    @Select("SELECT id, username, password_hash, nickname, email, role, status, created_at, updated_at "
            + "FROM users WHERE username = #{username}")
    User findByUsername(String username);

    @Select("SELECT id, username, password_hash, nickname, email, role, status, created_at, updated_at "
            + "FROM users WHERE id = #{id}")
    User findById(Long id);

    @Insert("INSERT INTO users (username, password_hash, nickname, email, role, status) "
            + "VALUES (#{username}, #{passwordHash}, #{nickname}, #{email}, #{role}, #{status})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(User user);

    @Select("SELECT COUNT(*) FROM users WHERE username = #{username}")
    int countByUsername(String username);

    @Delete("DELETE FROM users")
    int deleteAll();
}

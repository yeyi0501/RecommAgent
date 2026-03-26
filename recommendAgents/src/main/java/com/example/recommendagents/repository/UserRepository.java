package com.example.recommendagents.repository;

import com.example.recommendagents.model.DomainModels.*;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

/**
 * 用户仓库接口
 * 用于 CRUD 操作和按用户名查询用户
 */
@Repository
public interface UserRepository extends JpaRepository<User, Long> {
    User findByUsername(String username);
}
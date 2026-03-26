package com.example.recommendagents.repository;

import com.example.recommendagents.model.DomainModels.UserProfile;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

/**
 * 用户画像仓库接口
 * 用于 CRUD 操作和按用户查询用户画像
 */
@Repository
public interface UserProfileRepository extends JpaRepository<UserProfile, Long> {
    UserProfile findByUserId(Long userId);
}
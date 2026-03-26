package com.example.recommendagents.repository;

import com.example.recommendagents.model.DomainModels.ProfileCandidate;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.List;

/**
 * 画像候选人仓库接口
 * 用于 CRUD 操作和按用户查询画像候选人
 */
@Repository
public interface ProfileCandidateRepository extends JpaRepository<ProfileCandidate, String> {
    // 用于 "不满意 -> 重新生成" 流程中，查看当前轮次的结果
    List<ProfileCandidate> findByUserIdAndRound(Long userId, Integer round);

    // 用于 "3轮后强制选择" 流程中，前端拉取所有历史生成结果
    List<ProfileCandidate> findByUserIdOrderByCreatedAtDesc(Long userId);

    // 查找该用户当前已选中的画像 (用于清理旧状态，确保唯一性)
    List<ProfileCandidate> findByUserIdAndHasSelectedTrue(Long userId);
}
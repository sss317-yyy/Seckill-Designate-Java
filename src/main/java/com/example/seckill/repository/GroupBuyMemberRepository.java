package com.example.seckill.repository;

import com.example.seckill.entity.GroupBuyMember;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface GroupBuyMemberRepository extends JpaRepository<GroupBuyMember, Long> {

    List<GroupBuyMember> findByGroupId(Long groupId);

    List<GroupBuyMember> findByUserIdOrderByCreatedAtDesc(Long userId);

    Optional<GroupBuyMember> findByGroupIdAndUserId(Long groupId, Long userId);
}


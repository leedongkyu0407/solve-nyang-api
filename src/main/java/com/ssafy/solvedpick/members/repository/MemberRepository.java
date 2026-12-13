package com.ssafy.solvedpick.members.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.ssafy.solvedpick.members.domain.Member;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MemberRepository extends JpaRepository<Member, Long>{
	boolean existsByUsername(String username);
	Optional<Member> findByUsername(String username);
	Member findById(long l);
	@Query("SELECT m.id FROM Member m")
	List<Long> findAllIds();

	/** 여러 회원 행을 id 오름차순으로 SELECT ... FOR UPDATE 한다 (잠금 순서 고정 → 교차 구매 데드락 방지). */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("SELECT m FROM Member m WHERE m.id IN :ids ORDER BY m.id")
	List<Member> findAllByIdForUpdate(@Param("ids") List<Long> ids);
}

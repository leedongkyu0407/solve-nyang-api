package com.ssafy.solvedpick.members.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

import com.ssafy.solvedpick.members.domain.Member;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

public interface MemberRepository extends JpaRepository<Member, Long>{
	boolean existsByUsername(String username);
	Optional<Member> findByUsername(String username);
	Member findById(long l);
	@Query("SELECT m.id FROM Member m")
	List<Long> findAllIds();
	@Query("SELECT m.id FROM Member m WHERE m.username = :username")
	Optional<Long> findIdByUsername(@Param("username") String username);
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("SELECT m FROM Member m WHERE m.id = :id")
	Optional<Member> findByIdForUpdate(@Param("id") Long id);
}

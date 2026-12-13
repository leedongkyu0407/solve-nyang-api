package com.ssafy.solvedpick.members.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.ssafy.solvedpick.members.domain.Member;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MemberRepository extends JpaRepository<Member, Long>{
	boolean existsByUsername(String username);
	Optional<Member> findByUsername(String username);
	Member findById(long l);
	@Query("SELECT m.id FROM Member m")
	List<Long> findAllIds();

	/**
	 * 잔액이 충분할 때만 차감한다. 잔액 확인과 차감을 한 문장으로 처리하므로
	 * 동시 요청에서도 잔액 초과 사용이나 차감 유실이 생기지 않는다.
	 * @return 차감되면 1, 잔액이 부족하면 0
	 */
	@Modifying
	@Query("UPDATE Member m SET m.point = m.point - :amount WHERE m.id = :id AND m.point >= :amount")
	int decreasePointIfEnough(@Param("id") Long id, @Param("amount") long amount);

	/** 현재 DB 값에 더하므로(읽고-계산하고-쓰기 아님) 동시 적립이 유실되지 않는다. */
	@Modifying
	@Query("UPDATE Member m SET m.point = m.point + :amount WHERE m.id = :id")
	int increasePoint(@Param("id") Long id, @Param("amount") long amount);
}

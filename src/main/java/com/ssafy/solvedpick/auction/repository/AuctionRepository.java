package com.ssafy.solvedpick.auction.repository;

import com.ssafy.solvedpick.auction.domain.Auction;
import com.ssafy.solvedpick.members.domain.Member;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface AuctionRepository extends JpaRepository<Auction, Long> {

    @EntityGraph(attributePaths = {"ownedAvatar", "ownedAvatar.avatar", "ownedAvatar.member"})
    Page<Auction> findAllByOwnedAvatar_Avatar_KoreanNameContainingAndSoldAndCancelledFalse(
            String keyword, Boolean sold, Pageable pageable
    );

    @EntityGraph(attributePaths = {"ownedAvatar", "ownedAvatar.avatar", "ownedAvatar.member"})
    Page<Auction> findAllBySoldAndCancelledFalse(Boolean sold, Pageable pageable);

    @EntityGraph(attributePaths = {"ownedAvatar", "ownedAvatar.avatar", "ownedAvatar.member"})
    Page<Auction> findAllByOwnedAvatar_Avatar_KoreanNameContainingAndSoldAndOwnedAvatar_Avatar_GradeAndCancelledFalse(
            String keyword, Boolean sold, Integer grade, Pageable pageable
    );

    @EntityGraph(attributePaths = {"ownedAvatar", "ownedAvatar.avatar", "ownedAvatar.member"})
    Page<Auction> findAllByOwnedAvatar_Avatar_GradeAndSoldAndCancelledFalse(
            Integer grade, Boolean sold, Pageable pageable
    );

    @EntityGraph(attributePaths = {"ownedAvatar", "ownedAvatar.avatar", "ownedAvatar.member"})
    Optional<Auction> findById(Long id);

    /** 락 키를 만들 때 쓴다. 엔티티를 올리지 않으므로 이후 트랜잭션이 오래된 값을 재사용하지 않는다. */
    @Query("SELECT a.ownedAvatar.member.id FROM Auction a WHERE a.id = :id")
    Optional<Long> findSellerIdById(@Param("id") Long id);

    @EntityGraph(attributePaths = {"ownedAvatar", "ownedAvatar.avatar", "ownedAvatar.member"})
    Optional<Auction> findByIdAndOwnedAvatar_Member(Long id, Member member);

    @EntityGraph(attributePaths = {"ownedAvatar", "ownedAvatar.avatar", "ownedAvatar.member"})
    Page<Auction> findAllByOwnedAvatar_Member(Member member, Pageable pageable);

    @EntityGraph(attributePaths = {"ownedAvatar", "ownedAvatar.avatar", "ownedAvatar.member"})
    Page<Auction> findAllByOwnedAvatar_MemberAndSoldTrue(Member member, Pageable pageable);

    @EntityGraph(attributePaths = {"ownedAvatar", "ownedAvatar.avatar", "ownedAvatar.member"})
    Page<Auction> findAllByOwnedAvatar_MemberAndCancelledTrue(Member member, Pageable pageable);

    @EntityGraph(attributePaths = {"ownedAvatar", "ownedAvatar.avatar", "ownedAvatar.member"})
    Page<Auction> findAllByOwnedAvatar_MemberAndSoldFalseAndCancelledFalse(Member member, Pageable pageable);
}

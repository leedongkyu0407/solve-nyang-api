package com.ssafy.solvedpick.auction.repository;

import com.ssafy.solvedpick.auction.domain.Auction;
import com.ssafy.solvedpick.members.domain.Member;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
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

    /**
     * 판매 중(미판매·미취소)일 때만 판매 완료로 바꾼다.
     * 확인과 변경을 한 문장으로 처리하므로, 동시에 요청해도 1건만 1을 반환한다.
     */
    @Modifying
    @Query("UPDATE Auction a SET a.sold = true WHERE a.id = :id AND a.sold = false AND a.cancelled = false")
    int markSoldIfOnSale(@Param("id") Long id);

    /** 판매 중일 때만 취소한다. 구매와 경쟁하면 둘 중 먼저 반영된 쪽만 1을 반환한다. */
    @Modifying
    @Query("UPDATE Auction a SET a.cancelled = true WHERE a.id = :id AND a.sold = false AND a.cancelled = false")
    int markCancelledIfOnSale(@Param("id") Long id);
}

package com.ssafy.solvedpick.auction.service;

import com.ssafy.solvedpick.auction.domain.Auction;
import com.ssafy.solvedpick.auction.repository.AuctionRepository;
import com.ssafy.solvedpick.members.domain.Member;
import com.ssafy.solvedpick.ownedavatar.domain.OwnedAvatar;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.HttpClientErrorException;

@Service
@Transactional
@RequiredArgsConstructor
public class AuctionService {

    private final AuctionRepository auctionRepository;

    @Transactional(readOnly = true)
    public Page<Auction> findMerchandiseWithKeyword(String keyword, Boolean sold, Pageable pageable) {
        return auctionRepository.findAllByOwnedAvatar_Avatar_KoreanNameContainingAndSoldAndCancelledFalse(
                keyword, sold, pageable
        );
    }

    @Transactional(readOnly = true)
    public Page<Auction> findMerchandise(Boolean sold, Pageable pageable) {
        return auctionRepository.findAllBySoldAndCancelledFalse(sold, pageable);
    }

    @Transactional(readOnly = true)
    public Page<Auction> findMerchandiseWithKeywordAndGrade(
            String keyword, Boolean sold, int grade, Pageable pageable
    ) {
        return auctionRepository
                .findAllByOwnedAvatar_Avatar_KoreanNameContainingAndSoldAndOwnedAvatar_Avatar_GradeAndCancelledFalse(
                        keyword, sold, grade, pageable
                );
    }

    @Transactional(readOnly = true)
    public Page<Auction> findMerchandiseWithGrade(int grade, Boolean sold, Pageable pageable) {
        return auctionRepository.findAllByOwnedAvatar_Avatar_GradeAndSoldAndCancelledFalse(grade, sold, pageable);
    }

    public Auction cancelAuction(Long auctionId, Member member) {
        // 경매 행을 잠근 뒤 상태를 확인하므로, 구매와 동시에 와도 한쪽은 커밋 후 최신 상태를 본다
        Auction auction = auctionRepository.findByIdForUpdate(auctionId)
                .filter(a -> a.getOwnedAvatar().getMember().getId().equals(member.getId()))
                .orElseThrow(() -> new HttpClientErrorException(
                        HttpStatus.BAD_REQUEST,
                        "존재하지 않는 아바타입니다."
                ));
        validateAuctionAvailable(auction);
        auction.cancel();

        return auction;
    }

    public Auction buyAvatar(Long id) {
        Auction auction = auctionRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new HttpClientErrorException(
                        HttpStatus.BAD_REQUEST,
                        "존재하지 않는 아바타입니다."
                ));
        validateAuctionAvailable(auction);
        auction.sold();

        return auction;
    }

    private void validateAuctionAvailable(Auction auction) {
        if (auction.getSold()) {
            throw new HttpClientErrorException(HttpStatus.BAD_REQUEST, "이미 판매된 아바타입니다.");
        }

        if (auction.getCancelled()) {
            throw new HttpClientErrorException(HttpStatus.BAD_REQUEST, "이미 취소된 아바타입니다.");
        }
    }

    @Transactional(readOnly = true)
    public Page<Auction> findMemberHistoryAll(Member member, Pageable pageable) {
        return auctionRepository.findAllByOwnedAvatar_Member(member, pageable);
    }

    @Transactional(readOnly = true)
    public Page<Auction> findMemberHistorySold(Member member, Pageable pageable) {
        return auctionRepository.findAllByOwnedAvatar_MemberAndSoldTrue(member, pageable);
    }

    @Transactional(readOnly = true)
    public Page<Auction> findMemberHistoryCancelled(Member member, Pageable pageable) {
        return auctionRepository.findAllByOwnedAvatar_MemberAndCancelledTrue(member, pageable);
    }

    @Transactional(readOnly = true)
    public Page<Auction> findMemberHistoryOnStatus(Member member, Pageable pageable) {
        return auctionRepository.findAllByOwnedAvatar_MemberAndSoldFalseAndCancelledFalse(member, pageable);
    }

    public void createAuction(OwnedAvatar ownedAvatar, Long price) {
        Auction auction = Auction.builder()
                .price(price)
                .ownedAvatar(ownedAvatar)
                .build();

        auctionRepository.save(auction);
    }
}

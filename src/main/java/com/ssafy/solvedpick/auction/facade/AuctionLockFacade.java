package com.ssafy.solvedpick.auction.facade;

import com.ssafy.solvedpick.auction.dto.AuctionBuyRequestDTO;
import com.ssafy.solvedpick.auction.dto.AuctionCancelRequestDTO;
import com.ssafy.solvedpick.auction.repository.AuctionRepository;
import com.ssafy.solvedpick.auth.service.AuthService;
import lombok.RequiredArgsConstructor;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;

import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

/**
 * 구매/취소를 Redis 분산 락으로 감싼다.
 *
 * 락은 트랜잭션이 커밋된 뒤에 풀어야 다음 요청이 최신 값을 읽는다.
 * 그래서 AuctionFacade(@Transactional)와 분리했고, 이 클래스에는 @Transactional 을 붙이지 않는다.
 *
 * 락 순서는 항상 상품 → 회원(id 오름차순)이다. 모두 같은 순서를 지켜야 교착 상태가 생기지 않는다.
 */
@Component
@RequiredArgsConstructor
public class AuctionLockFacade {

    private static final String AUCTION_LOCK_PREFIX = "lock:auction:";
    private static final String MEMBER_LOCK_PREFIX = "lock:member:";
    private static final long WAIT_SECONDS = 5;

    private final AuctionFacade auctionFacade;
    private final AuctionRepository auctionRepository;
    private final AuthService authService;
    private final RedissonClient redissonClient;

    public void buyAvatar(AuctionBuyRequestDTO requestDTO) {
        Long auctionId = requestDTO.getId();

        withLock(auctionLock(auctionId), () -> {
            // 포인트가 바뀌는 두 회원도 잠가, 다른 상품의 거래와 겹치지 않게 한다
            RLock memberLock = memberLock(authService.getCurrentMemberId(), findSellerId(auctionId));
            withLock(memberLock, () -> auctionFacade.buyAvatar(requestDTO));
        });
    }

    public void cancelSale(AuctionCancelRequestDTO requestDTO) {
        withLock(auctionLock(requestDTO.getId()), () -> auctionFacade.cancelSale(requestDTO));
    }

    private RLock auctionLock(Long auctionId) {
        return redissonClient.getLock(AUCTION_LOCK_PREFIX + auctionId);
    }

    /** 두 회원의 락을 하나로 묶는다. id 순서대로 잡고, 시간 안에 모두 잡지 못하면 잡은 락을 푼다. */
    private RLock memberLock(Long buyerId, Long sellerId) {
        RLock[] locks = Stream.of(buyerId, sellerId)
                .distinct()
                .sorted()
                .map(id -> redissonClient.getLock(MEMBER_LOCK_PREFIX + id))
                .toArray(RLock[]::new);

        return redissonClient.getMultiLock(locks);
    }

    private Long findSellerId(Long auctionId) {
        return auctionRepository.findSellerIdById(auctionId)
                .orElseThrow(() -> new HttpClientErrorException(
                        HttpStatus.BAD_REQUEST,
                        "존재하지 않는 아바타입니다."
                ));
    }

    private void withLock(RLock lock, Runnable action) {
        if (!tryLock(lock)) {
            throw lockUnavailable();
        }
        try {
            action.run();
        } finally {
            lock.unlock();
        }
    }

    /** 점유 시간(leaseTime)을 지정하지 않으면, 작업이 끝날 때까지 Redisson 이 락 만료를 자동 연장한다. */
    private boolean tryLock(RLock lock) {
        try {
            return lock.tryLock(WAIT_SECONDS, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw lockUnavailable();
        }
    }

    private HttpClientErrorException lockUnavailable() {
        return new HttpClientErrorException(HttpStatus.CONFLICT, "요청이 몰리고 있습니다. 잠시 후 다시 시도해 주세요.");
    }
}

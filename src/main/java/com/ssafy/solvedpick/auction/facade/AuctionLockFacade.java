package com.ssafy.solvedpick.auction.facade;

import com.ssafy.solvedpick.auction.dto.AuctionBuyRequestDTO;
import com.ssafy.solvedpick.auction.dto.AuctionCancelRequestDTO;
import lombok.RequiredArgsConstructor;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;

import java.util.concurrent.TimeUnit;

/**
 * 구매/취소를 Redis 분산 락으로 감싼다.
 *
 * 락은 트랜잭션이 커밋된 뒤에 풀어야 다음 요청이 최신 값을 읽는다.
 * 그래서 AuctionFacade(@Transactional)와 분리했고, 이 클래스에는 @Transactional 을 붙이지 않는다.
 */
@Component
@RequiredArgsConstructor
public class AuctionLockFacade {

    private static final String AUCTION_LOCK_PREFIX = "lock:auction:";
    private static final long WAIT_SECONDS = 5;

    private final AuctionFacade auctionFacade;
    private final RedissonClient redissonClient;

    public void buyAvatar(AuctionBuyRequestDTO requestDTO) {
        withAuctionLock(requestDTO.getId(), () -> auctionFacade.buyAvatar(requestDTO));
    }

    public void cancelSale(AuctionCancelRequestDTO requestDTO) {
        withAuctionLock(requestDTO.getId(), () -> auctionFacade.cancelSale(requestDTO));
    }

    private void withAuctionLock(Long auctionId, Runnable action) {
        RLock lock = redissonClient.getLock(AUCTION_LOCK_PREFIX + auctionId);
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

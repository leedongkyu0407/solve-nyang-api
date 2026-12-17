package com.ssafy.solvedpick.auction.facade;

import com.ssafy.solvedpick.auction.dto.AuctionBuyRequestDTO;
import com.ssafy.solvedpick.auction.dto.AuctionCancelRequestDTO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;

import java.util.concurrent.ThreadLocalRandom;

/**
 * 버전 충돌이나 데드락으로 실패한 구매/취소를 새 트랜잭션에서 다시 시도한다.
 *
 * 한 번 실패한 트랜잭션은 롤백되어 다시 쓸 수 없으므로, 재시도는 트랜잭션 바깥에서 해야 한다.
 * 그래서 AuctionFacade(@Transactional)와 분리했고, 이 클래스에는 @Transactional 을 붙이지 않는다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AuctionRetryFacade {

    private static final int MAX_ATTEMPTS = 10;
    private static final long MIN_BACKOFF_MS = 10;
    private static final long BACKOFF_STEP_MS = 20;

    private final AuctionFacade auctionFacade;

    public void buyAvatar(AuctionBuyRequestDTO requestDTO) {
        retryOnConflict(() -> auctionFacade.buyAvatar(requestDTO));
    }

    public void cancelSale(AuctionCancelRequestDTO requestDTO) {
        retryOnConflict(() -> auctionFacade.cancelSale(requestDTO));
    }

    private void retryOnConflict(Runnable action) {
        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            try {
                action.run();
                return;
            } catch (OptimisticLockingFailureException | CannotAcquireLockException e) {
                // 포인트 부족, 이미 판매됨 같은 비즈니스 예외는 여기서 잡지 않으므로 바로 실패한다
                log.info("경매 거래 충돌: {}회차 실패 ({})", attempt, e.getClass().getSimpleName());
                if (attempt < MAX_ATTEMPTS) {
                    backoff(attempt);
                }
            }
        }
        throw tooManyConflicts();
    }

    /** 충돌한 요청들이 같은 시각에 다시 부딪히지 않도록 무작위로 쉰다. 회차가 늘수록 범위를 넓힌다. */
    private void backoff(int attempt) {
        try {
            Thread.sleep(ThreadLocalRandom.current()
                    .nextLong(MIN_BACKOFF_MS, MIN_BACKOFF_MS + BACKOFF_STEP_MS * attempt));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw tooManyConflicts();
        }
    }

    private HttpClientErrorException tooManyConflicts() {
        return new HttpClientErrorException(HttpStatus.CONFLICT, "요청이 몰리고 있습니다. 잠시 후 다시 시도해 주세요.");
    }
}

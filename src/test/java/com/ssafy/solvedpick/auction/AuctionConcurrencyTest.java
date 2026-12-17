package com.ssafy.solvedpick.auction;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.ssafy.solvedpick.auction.domain.Auction;
import com.ssafy.solvedpick.auction.dto.AuctionBuyRequestDTO;
import com.ssafy.solvedpick.auction.dto.AuctionCancelRequestDTO;
import com.ssafy.solvedpick.auction.facade.AuctionRetryFacade;
import com.ssafy.solvedpick.auction.repository.AuctionRepository;
import com.ssafy.solvedpick.avatars.domain.Avatar;
import com.ssafy.solvedpick.avatars.repository.AvatarRepository;
import com.ssafy.solvedpick.members.domain.Member;
import com.ssafy.solvedpick.members.repository.MemberRepository;
import com.ssafy.solvedpick.ownedavatar.domain.OwnedAvatar;
import com.ssafy.solvedpick.ownedavatar.repository.OwnedAvatarRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.client.HttpClientErrorException;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 경매 구매/취소의 동시성 문제 재현 테스트.
 *
 * 모든 테스트는 "올바른 동작"을 단언한다. 따라서 동시성 제어가 없는 현재 코드에서는
 * 실패(빨간불)하는 것이 정상이며, 락/원자적 쿼리 적용 후 통과해야 한다.
 */
@SpringBootTest
@ActiveProfiles("test")
@Testcontainers
class AuctionConcurrencyTest {

    @Container
    @ServiceConnection
    static MySQLContainer<?> mysql = new MySQLContainer<>("mysql:8.0");

    private static final long INITIAL_POINT = 5_000L;
    private static final long PRICE = 1_000L;
    private static final long SELLER_INCOME = (long) Math.ceil(PRICE * 0.95); // 수수료 5%

    @Autowired AuctionRetryFacade auctionRetryFacade;
    @Autowired AuctionRepository auctionRepository;
    @Autowired OwnedAvatarRepository ownedAvatarRepository;
    @Autowired MemberRepository memberRepository;
    @Autowired AvatarRepository avatarRepository;

    private final AtomicInteger seq = new AtomicInteger();

    /** 재시도 횟수를 세기 위해 AuctionRetryFacade 의 충돌 로그를 모은다. */
    private final ListAppender<ILoggingEvent> conflictLogs = new ListAppender<>();

    @BeforeEach
    void collectConflictLogs() {
        conflictLogs.start();
        retryLogger().setLevel(Level.INFO);
        retryLogger().addAppender(conflictLogs);
    }

    @AfterEach
    void cleanUp() {
        retryLogger().detachAppender(conflictLogs);
        auctionRepository.deleteAllInBatch();
        ownedAvatarRepository.deleteAllInBatch();
        memberRepository.deleteAllInBatch();
        avatarRepository.deleteAllInBatch();
    }

    @Test
    @DisplayName("같은 상품에 100명이 동시에 구매하면 1명만 성공해야 한다 (이중 판매)")
    void sameAuction_concurrentBuy_onlyOneSucceeds() throws InterruptedException {
        Member seller = createMember(INITIAL_POINT);
        Auction auction = createAuction(seller, PRICE);
        List<Member> buyers = IntStream.range(0, 100).mapToObj(i -> createMember(INITIAL_POINT)).toList();

        Result result = runConcurrently(buyers.stream()
                .map(buyer -> task(buyer, () -> auctionRetryFacade.buyAvatar(buyRequest(auction.getId()))))
                .toList());

        long purchased = ownedAvatarRepository.count() - 1; // 판매자 보유분 제외
        long sellerPoint = pointOf(seller);
        report("이중 판매", result,
                "구매로 생긴 아바타 수=" + purchased + ", 판매자 포인트=" + sellerPoint);

        assertThat(result.success()).as("구매 성공 건수").isEqualTo(1);
        assertThat(purchased).as("구매로 지급된 아바타 수").isEqualTo(1);
        assertThat(sellerPoint).as("판매자 포인트").isEqualTo(INITIAL_POINT + SELLER_INCOME);
    }

    @Test
    @DisplayName("한 판매자의 상품 10개가 동시에 팔리면 판매 대금이 모두 적립되어야 한다 (lost update)")
    void sameSeller_concurrentSales_noLostUpdate() throws InterruptedException {
        Member seller = createMember(INITIAL_POINT);
        List<Auction> auctions = IntStream.range(0, 10).mapToObj(i -> createAuction(seller, PRICE)).toList();
        List<Member> buyers = auctions.stream().map(a -> createMember(INITIAL_POINT)).toList();

        List<Runnable> tasks = new ArrayList<>();
        for (int i = 0; i < auctions.size(); i++) {
            Long auctionId = auctions.get(i).getId();
            tasks.add(task(buyers.get(i), () -> auctionRetryFacade.buyAvatar(buyRequest(auctionId))));
        }
        Result result = runConcurrently(tasks);

        long sellerPoint = pointOf(seller);
        long expected = INITIAL_POINT + SELLER_INCOME * result.success();
        report("판매 대금 유실", result, "판매자 포인트=" + sellerPoint + " (기대값 " + expected + ")");

        assertThat(result.success()).as("구매 성공 건수 (서로 다른 상품이므로 모두 팔려야 한다)").isEqualTo(auctions.size());
        assertThat(sellerPoint).as("판매자 포인트").isEqualTo(expected);
    }

    @Test
    @DisplayName("1개 살 포인트만 있는 구매자가 10개를 동시에 사면 1개만 성공해야 한다 (잔액 초과 사용)")
    void sameBuyer_concurrentBuys_cannotOverspend() throws InterruptedException {
        Member buyer = createMember(PRICE);
        List<Auction> auctions = IntStream.range(0, 10)
                .mapToObj(i -> createAuction(createMember(INITIAL_POINT), PRICE))
                .toList();

        Result result = runConcurrently(auctions.stream()
                .map(a -> task(buyer, () -> auctionRetryFacade.buyAvatar(buyRequest(a.getId()))))
                .toList());

        long buyerPoint = pointOf(buyer);
        long purchased = ownedAvatarRepository.count() - auctions.size();
        report("잔액 초과 사용", result, "구매자 포인트=" + buyerPoint + ", 지급된 아바타 수=" + purchased);

        assertThat(result.success()).as("구매 성공 건수").isEqualTo(1);
        assertThat(purchased).as("지급된 아바타 수").isEqualTo(1);
        assertThat(buyerPoint).as("구매자 포인트").isZero();
        assertThat(auctionRepository.findAll().stream().filter(Auction::getSold).count())
                .as("판매 완료 상품 수 (잔액 부족으로 실패한 구매는 판매 처리도 롤백)").isEqualTo(1);
    }

    @Test
    @DisplayName("판매 취소와 구매가 동시에 들어오면 둘 중 하나만 성공해야 한다")
    void cancelAndBuy_concurrently_onlyOneSucceeds() throws InterruptedException {
        int rounds = 30;
        int bothSucceeded = 0;
        long totalMs = 0;

        for (int round = 0; round < rounds; round++) {
            Member seller = createMember(INITIAL_POINT);
            Member buyer = createMember(INITIAL_POINT);
            Auction auction = createAuction(seller, PRICE);

            Result result = runConcurrently(List.of(
                    task(seller, () -> auctionRetryFacade.cancelSale(cancelRequest(auction.getId()))),
                    task(buyer, () -> auctionRetryFacade.buyAvatar(buyRequest(auction.getId())))
            ));
            totalMs += result.elapsedMs();
            if (result.success() == 2) {
                bothSucceeded++;
            }
        }
        System.out.printf("%n[취소 vs 구매] %d회 중 취소와 구매가 모두 성공한 횟수=%d, 총 소요=%dms, %s%n",
                rounds, bothSucceeded, totalMs, conflictSummary(rounds * 2));

        assertThat(bothSucceeded).as("취소와 구매가 모두 성공한 라운드 수").isZero();
    }

    // ---------------------------------------------------------------- helpers

    private Member createMember(long point) {
        return memberRepository.save(Member.builder()
                .username("user" + seq.incrementAndGet())
                .password("test")
                .point(point)
                .build());
    }

    /** 판매 등록된 상태(보유 아바타 sold=true + 경매 글)를 만든다. */
    private Auction createAuction(Member seller, long price) {
        int n = seq.incrementAndGet();
        Avatar avatar = avatarRepository.save(Avatar.builder()
                .name("avatar" + n)
                .koreanName("아바타" + n)
                .grade(1)
                .build());
        OwnedAvatar ownedAvatar = ownedAvatarRepository.save(OwnedAvatar.builder()
                .member(seller)
                .avatar(avatar)
                .sold(true)
                .build());
        return auctionRepository.save(Auction.builder()
                .ownedAvatar(ownedAvatar)
                .price(price)
                .build());
    }

    private long pointOf(Member member) {
        return memberRepository.findByUsername(member.getUsername()).orElseThrow().getPoint();
    }

    private static AuctionBuyRequestDTO buyRequest(Long auctionId) {
        AuctionBuyRequestDTO dto = new AuctionBuyRequestDTO();
        ReflectionTestUtils.setField(dto, "id", auctionId);
        return dto;
    }

    private static AuctionCancelRequestDTO cancelRequest(Long auctionId) {
        AuctionCancelRequestDTO dto = new AuctionCancelRequestDTO();
        ReflectionTestUtils.setField(dto, "id", auctionId);
        return dto;
    }

    /** 해당 회원으로 로그인한 상태(SecurityContext)에서 action 을 실행하는 작업. */
    private static Runnable task(Member member, Runnable action) {
        String username = member.getUsername();
        return () -> {
            SecurityContextHolder.getContext().setAuthentication(
                    new UsernamePasswordAuthenticationToken(username, null, List.of()));
            try {
                action.run();
            } finally {
                SecurityContextHolder.clearContext();
            }
        };
    }

    /** 모든 작업을 준비시킨 뒤 동시에 출발시키고, 성공/실패 건수와 소요 시간을 센다. */
    private static Result runConcurrently(List<Runnable> tasks) throws InterruptedException {
        int n = tasks.size();
        ExecutorService pool = Executors.newFixedThreadPool(n);
        CountDownLatch ready = new CountDownLatch(n);
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(n);
        AtomicInteger success = new AtomicInteger();
        Map<String, Integer> failures = new ConcurrentHashMap<>();

        for (Runnable t : tasks) {
            pool.submit(() -> {
                ready.countDown();
                try {
                    start.await();
                    t.run();
                    success.incrementAndGet();
                } catch (Exception e) {
                    failures.merge(failureReason(e), 1, Integer::sum);
                } finally {
                    done.countDown();
                }
            });
        }
        ready.await();
        long begin = System.nanoTime();
        start.countDown();
        assertThat(done.await(60, TimeUnit.SECONDS)).as("모든 요청 완료").isTrue();
        long elapsedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - begin);
        pool.shutdown();

        return new Result(success.get(), new TreeMap<>(failures), elapsedMs);
    }

    /** 실패 원인 분류: 비즈니스 거절은 메시지, 그 외(데드락·락 충돌 등)는 예외 타입. */
    private static String failureReason(Exception e) {
        if (e instanceof HttpClientErrorException http) {
            return http.getStatusText();
        }
        return e.getClass().getSimpleName();
    }

    private void report(String name, Result result, String detail) {
        System.out.printf("%n[%s] 성공=%d, 실패=%d %s, 소요=%dms, %s%n",
                name, result.success(), result.failure(), result.failures(), result.elapsedMs(),
                detail + ", " + conflictSummary(result.success() + result.failure()));
    }

    private static Logger retryLogger() {
        return (Logger) LoggerFactory.getLogger(AuctionRetryFacade.class);
    }

    /** 충돌 로그 1건 = 실패한 시도 1회. 요청 수에 더하면 총 시도 횟수가 된다. */
    private String conflictSummary(int requests) {
        List<ILoggingEvent> events = List.copyOf(conflictLogs.list);
        int maxFailedAttempt = events.stream().mapToInt(e -> (int) e.getArgumentArray()[0]).max().orElse(0);
        Map<Object, Integer> causes = new TreeMap<>();
        events.forEach(e -> causes.merge(e.getArgumentArray()[1], 1, Integer::sum));
        return "요청=" + requests + ", 충돌=" + events.size() + " " + causes + ", 한 요청의 최다 충돌=" + maxFailedAttempt;
    }

    private record Result(int success, Map<String, Integer> failures, long elapsedMs) {
        int failure() {
            return failures.values().stream().mapToInt(Integer::intValue).sum();
        }
    }
}

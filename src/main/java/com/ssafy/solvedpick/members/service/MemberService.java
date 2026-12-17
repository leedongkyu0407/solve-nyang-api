package com.ssafy.solvedpick.members.service;

import com.ssafy.solvedpick.common.utils.point.Tier;
import com.ssafy.solvedpick.facade.UserFacade;
import com.ssafy.solvedpick.memberdisplay.domain.MemberDisplay;
import com.ssafy.solvedpick.members.dto.BasicUsernameResponse;
import com.ssafy.solvedpick.members.dto.UserPointResponse;
import com.ssafy.solvedpick.members.dto.UserProfileResponse;
import com.ssafy.solvedpick.members.repository.MemberRepository;
import lombok.extern.slf4j.Slf4j;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;

import java.util.Comparator;
import java.util.stream.Stream;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import com.ssafy.solvedpick.members.domain.Member;

import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.HttpClientErrorException;

@Slf4j
@Service
@RequiredArgsConstructor
public class MemberService {

    private static final double FEE = 0.95;

    private final UserFacade userFacade;
    private final MemberRepository memberRepository;
    private final EntityManager entityManager;

    public BasicUsernameResponse getUsername(Member member) {

        return BasicUsernameResponse.builder()
                .username(member.getUsername())
                .build();
    }

    @Transactional
    public void updateUserProcess(Long memberId) {
        Member member = memberRepository.findById(memberId)
                .orElseThrow(() -> new IllegalStateException("Member not found: " + memberId));
        log.info("update user process: {}", member.getUsername());
        userFacade.syncUserInfo(member);
    }
    
    public UserPointResponse getUserPoint(Member member){
        return UserPointResponse.builder()
                .point(member.getPoint())
                .build();
    }

    /**
     * 정산할 두 회원 행을 id 오름차순으로 비관적 락을 건다. 트랜잭션이 끝날 때까지 유지된다.
     *
     * 잠금 쿼리(@Lock + SELECT) 대신 refresh 를 쓰는 이유: 구매자처럼 이미 영속성 컨텍스트에
     * 로드된 엔티티는 잠금 쿼리가 최신 행을 읽어도 기존 인스턴스를 그대로 반환해(상태 갱신 X)
     * 오래된 잔액으로 검사하게 된다. refresh 는 SELECT ... FOR UPDATE 결과로 상태를 덮어쓴다.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void lockForSettlement(Member buyer, Member seller) {
        Stream.of(buyer, seller)
                .sorted(Comparator.comparing(Member::getId))
                .forEach(member -> entityManager.refresh(member, LockModeType.PESSIMISTIC_WRITE));
    }

    public void sellAvatar(Member seller, Long point) {
        long result = (long) Math.ceil(point * FEE);
        seller.addPoint(result);
    }

    public void buyAvatar(Member buyer, Long point) {
        if (buyer.getPoint() < point) {
            throw new HttpClientErrorException(HttpStatus.PAYMENT_REQUIRED, "남은 포인트가 부족합니다.");
        }

        buyer.usePoint(point);
    }
}
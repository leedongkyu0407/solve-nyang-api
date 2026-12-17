package com.ssafy.solvedpick.members.service;

import com.ssafy.solvedpick.common.utils.point.Tier;
import com.ssafy.solvedpick.facade.UserFacade;
import com.ssafy.solvedpick.memberdisplay.domain.MemberDisplay;
import com.ssafy.solvedpick.members.dto.BasicUsernameResponse;
import com.ssafy.solvedpick.members.dto.UserPointResponse;
import com.ssafy.solvedpick.members.dto.UserProfileResponse;
import com.ssafy.solvedpick.members.repository.MemberRepository;
import lombok.extern.slf4j.Slf4j;

import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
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
     * 정산할 두 회원 행을 id 오름차순으로 비관적 락을 걸고 최신 상태로 읽는다. 락은 트랜잭션이 끝날 때까지 유지된다.
     *
     * 주의: 이 메서드를 부르기 전에 같은 트랜잭션에서 두 회원을 엔티티로 조회하면 안 된다.
     * 이미 영속성 컨텍스트에 있는 엔티티는 잠금 쿼리가 최신 행을 읽어도 상태가 갱신되지 않는다.
     * (refresh 로도 갱신할 수 있지만 CascadeType.ALL 을 따라 회원의 아바타 등 연관 데이터까지 모두 읽는다)
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public Map<Long, Member> lockForSettlement(Long buyerId, Long sellerId) {
        return Stream.of(buyerId, sellerId)
                .sorted()
                .map(id -> memberRepository.findByIdForUpdate(id)
                        .orElseThrow(() -> new RuntimeException("존재하지 않는 유저입니다.")))
                .collect(Collectors.toMap(Member::getId, Function.identity()));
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
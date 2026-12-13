package com.ssafy.solvedpick.members.service;

import com.ssafy.solvedpick.common.utils.point.Tier;
import com.ssafy.solvedpick.facade.UserFacade;
import com.ssafy.solvedpick.memberdisplay.domain.MemberDisplay;
import com.ssafy.solvedpick.members.dto.BasicUsernameResponse;
import com.ssafy.solvedpick.members.dto.UserPointResponse;
import com.ssafy.solvedpick.members.dto.UserProfileResponse;
import com.ssafy.solvedpick.members.repository.MemberRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import com.ssafy.solvedpick.members.domain.Member;

import lombok.RequiredArgsConstructor;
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
     * 경매 대금 정산: 구매자 포인트 차감, 판매자에게 수수료를 뗀 금액 적립.
     * 두 회원 행을 항상 id 오름차순으로 잠가, 서로의 상품을 동시에 사는 경우의 데드락을 막는다.
     */
    @Transactional
    public void settleAuction(Member buyer, Member seller, long price) {
        long income = (long) Math.ceil(price * FEE);

        if (buyer.getId() < seller.getId()) {
            withdraw(buyer, price);
            memberRepository.increasePoint(seller.getId(), income);
        } else {
            memberRepository.increasePoint(seller.getId(), income);
            withdraw(buyer, price);
        }
    }

    private void withdraw(Member buyer, long price) {
        if (memberRepository.decreasePointIfEnough(buyer.getId(), price) == 0) {
            throw new HttpClientErrorException(HttpStatus.PAYMENT_REQUIRED, "남은 포인트가 부족합니다.");
        }
    }
}
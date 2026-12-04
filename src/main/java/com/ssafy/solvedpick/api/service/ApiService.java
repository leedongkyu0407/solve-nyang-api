package com.ssafy.solvedpick.api.service;

import com.ssafy.solvedpick.api.dto.UserData;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

@Slf4j
@Service
@RequiredArgsConstructor
public class ApiService {

    private final RestTemplate restTemplate;
    @Value("${API.BASEURL}")
    private String baseUrl;

    /**
     * solved.ac 사용자 공개 프로필 조회.
     * 티어/클래스/푼 문제 수/스트릭, 레벨별 푼 문제 수, 프로필 이름을 한 번의 호출로 가져온다.
     * 존재하지 않는 핸들이면 HttpClientErrorException.NotFound 를 던진다.
     */
    public UserData getUserInfo(String username) {
        log.debug("Calling solved.ac API: /users/{}", username);
        UserData response = restTemplate.getForObject(baseUrl + "/users/{handle}", UserData.class, username);
        log.debug("Parsed Response: {}", response);
        return response;
    }
}

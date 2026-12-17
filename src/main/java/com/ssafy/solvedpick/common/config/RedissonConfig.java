package com.ssafy.solvedpick.common.config;

import org.redisson.Redisson;
import org.redisson.api.RedissonClient;
import org.redisson.config.Config;
import org.springframework.boot.autoconfigure.data.redis.RedisConnectionDetails;
import org.springframework.boot.autoconfigure.data.redis.RedisProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** 분산 락용 Redisson 클라이언트. 접속 정보는 기존 spring.data.redis.* 설정을 그대로 쓴다. */
@Configuration
public class RedissonConfig {

    @Bean(destroyMethod = "shutdown")
    public RedissonClient redissonClient(RedisConnectionDetails connection, RedisProperties properties) {
        String scheme = properties.getSsl().isEnabled() ? "rediss://" : "redis://";
        RedisConnectionDetails.Standalone server = connection.getStandalone();

        Config config = new Config();
        config.setLazyInitialization(true); // Redis 가 꺼져 있어도 애플리케이션은 기동한다
        config.useSingleServer()
                .setAddress(scheme + server.getHost() + ":" + server.getPort())
                .setUsername(connection.getUsername())
                .setPassword(connection.getPassword());

        return Redisson.create(config);
    }
}

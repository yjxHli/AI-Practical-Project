package com.xjy.user.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * 密码哈希装配（BCrypt，仅哈希不存明文）。
 * Implements: spec.md#REQ-02（密码 8 位以上含字母数字，哈希存储）；db-design.md#TABLE-01 password_hash。
 */
@Configuration
public class PasswordEncoderConfig {

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}

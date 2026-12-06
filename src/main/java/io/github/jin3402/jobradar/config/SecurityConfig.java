package io.github.jin3402.jobradar.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;

import java.security.SecureRandom;
import java.util.HexFormat;

/**
 * 대시보드·API는 로그인한 사람만 본다 (회사별 점수가 외부에 노출되지 않게).
 * 헬스체크만 공개. CSRF는 SPA 방식(XSRF-TOKEN 쿠키 → X-XSRF-TOKEN 헤더)으로 켜 둔다.
 */
@Configuration
public class SecurityConfig {
    private static final Logger log = LoggerFactory.getLogger(SecurityConfig.class);

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/actuator/health").permitAll()
                        .anyRequest().authenticated())
                .formLogin(Customizer.withDefaults())
                .logout(Customizer.withDefaults())
                // API는 로그인 페이지로 보내지 않고 401을 준다 (대시보드 JS가 받아서 /login으로 이동)
                .exceptionHandling(ex -> ex.defaultAuthenticationEntryPointFor(
                        new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED),
                        PathPatternRequestMatcher.withDefaults().matcher("/api/**")))
                .csrf(csrf -> csrf.spa());
        return http.build();
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return PasswordEncoderFactories.createDelegatingPasswordEncoder();
    }

    @Bean
    UserDetailsService users(JobRadarProperties props, PasswordEncoder encoder) {
        String password = props.admin().password();
        if (password == null || password.isBlank()) {
            byte[] b = new byte[9];
            new SecureRandom().nextBytes(b);
            password = HexFormat.of().formatHex(b);
            log.warn("JOBRADAR_ADMIN_PASSWORD가 없어 임시 비밀번호를 만들었습니다: {} (재시작하면 바뀝니다)", password);
        }
        return new InMemoryUserDetailsManager(User.withUsername(props.admin().username())
                .password(encoder.encode(password)).roles("ADMIN").build());
    }
}

package ru.tsarin.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import ru.tsarin.repository.GameRepository;
import ru.tsarin.repository.JdbcGameRepository;

import javax.sql.DataSource;

@Configuration(proxyBeanMethods = false)
public class RepositoryConfig {

    @Bean
    public GameRepository gameRepository(DataSource dataSource) {
        return new JdbcGameRepository(dataSource);
    }
}

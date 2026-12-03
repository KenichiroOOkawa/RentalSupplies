package com.example.app;

import org.junit.jupiter.api.Test;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.junit.jupiter.api.Assertions.assertEquals;

@SpringBootTest
class ApplicationTests {
    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private SqlSessionTemplate sqlSessionTemplate;

    @Test
    void myBatisLoadsMapperXmlAndBindsParameters() {
        Integer result = sqlSessionTemplate.selectOne("databaseProbe.readValue", 7);
        assertEquals(7, result);
    }

    @Test
    void migrationAndDatabaseConnectionAreReady() {
        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT count(*) FROM flyway_schema_history WHERE version = '1' AND success",
                Integer.class));
        assertEquals(3, jdbcTemplate.queryForObject(
                "SELECT count(*) FROM information_schema.tables WHERE table_schema = 'public' "
                        + "AND table_name IN ('category', 'supply', 'rental_log')", Integer.class));
        assertEquals(4, jdbcTemplate.queryForObject(
                "SELECT count(*) FROM category WHERE category_name IN "
                        + "('機器（小型）', '機器（大型）', '本', 'その他')", Integer.class));
    }
}

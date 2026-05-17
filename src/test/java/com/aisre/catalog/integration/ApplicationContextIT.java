package com.aisre.catalog.integration;

import static org.assertj.core.api.Assertions.assertThat;

import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

class ApplicationContextIT extends AbstractIntegrationTest {

  @Autowired private DataSource dataSource;

  @Test
  void contextLoadsAndDatabaseIsReachable() {
    assertThat(dataSource).isNotNull();
    Integer one = new JdbcTemplate(dataSource).queryForObject("SELECT 1", Integer.class);
    assertThat(one).isEqualTo(1);
  }
}

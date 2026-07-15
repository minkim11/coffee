package com.example.coffee.menu.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.coffee.menu.entity.Menu;
import com.example.coffee.support.MySqlContainerConfig;
import com.example.coffee.support.RedisContainerConfig;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest
@ActiveProfiles("test")
@Import({MySqlContainerConfig.class, RedisContainerConfig.class})
class MenuRepositoryTest {

    @Autowired
    private MenuRepository menuRepository;

    @Test
    @DisplayName("메뉴를 ID 오름차순으로 조회하고 생성 및 수정 시각을 관리한다")
    void findsMenusOrderedByIdAndAuditsTimestamps() {
        Menu first = menuRepository.save(Menu.builder()
                .name("Americano")
                .price(4_000L)
                .available(true)
                .build());
        Menu second = menuRepository.save(Menu.builder()
                .name("Cafe Latte")
                .price(4_500L)
                .available(false)
                .build());
        menuRepository.flush();

        LocalDateTime createdAt = first.getCreatedAt();
        first.changePrice(4_100L);
        menuRepository.saveAndFlush(first);

        List<Menu> result = menuRepository.findAllByOrderByIdAsc();

        assertThat(result).extracting(Menu::getId)
                .containsExactly(first.getId(), second.getId());
        assertThat(first.getCreatedAt()).isEqualTo(createdAt);
        assertThat(first.getUpdatedAt()).isNotNull();
        assertThat(first.getUpdatedAt()).isAfterOrEqualTo(first.getCreatedAt());
        assertThat(second.getCreatedAt()).isNotNull();
        assertThat(second.getUpdatedAt()).isNotNull();
    }
}

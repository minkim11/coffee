package com.example.coffee.menu.service;

import com.example.coffee.menu.dto.MenuResponse;
import com.example.coffee.menu.repository.MenuRepository;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class MenuService {

    private final MenuRepository menuRepository;

    @Transactional(readOnly = true)
    public List<MenuResponse> getMenus() {
        return menuRepository.findAllByOrderByIdAsc().stream()
                .map(MenuResponse::from)
                .toList();
    }
}

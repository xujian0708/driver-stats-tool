package com.example.driverstats.controller;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * 页面控制器：渲染前端页面（Thymeleaf 模板 templates/index.html）
 */
@Controller
public class PageController {

    @GetMapping("/")
    public String index(Model model) {
        model.addAttribute("appName", "网约车司机运营统计");
        return "index";
    }
}

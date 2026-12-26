package com.pharmasync.head.web;

import com.pharmasync.head.service.HeadOfficeService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class RecallController {

    private final HeadOfficeService service;

    public RecallController(HeadOfficeService service) {
        this.service = service;
    }

    @GetMapping("/recalls")
    public String recalls(Model model) {
        model.addAttribute("reports", service.recallReports());
        return "recalls";
    }
}

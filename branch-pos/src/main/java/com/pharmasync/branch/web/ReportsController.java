package com.pharmasync.branch.web;

import com.pharmasync.branch.service.BranchService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class ReportsController {

    private final BranchService service;

    public ReportsController(BranchService service) {
        this.service = service;
    }

    @GetMapping("/reports")
    public String reports(Model model) {
        model.addAttribute("report", service.reports());
        return "reports";
    }
}

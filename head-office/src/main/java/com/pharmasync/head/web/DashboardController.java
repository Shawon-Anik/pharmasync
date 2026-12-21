package com.pharmasync.head.web;

import com.pharmasync.head.service.HeadOfficeService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Head-office screen: stock across branches, sync status, conflict reports, recall and price actions. */
@Controller
public class DashboardController {

    private final HeadOfficeService service;

    public DashboardController(HeadOfficeService service) {
        this.service = service;
    }

    @GetMapping("/")
    public String dashboard(Model model) {
        model.addAttribute("view", service.snapshot());
        return "dashboard";
    }

    @PostMapping("/recall")
    public String recall(@RequestParam String batchId, RedirectAttributes redirect) {
        try {
            redirect.addFlashAttribute("message", service.publishRecall(batchId.trim()));
        } catch (IllegalArgumentException e) {
            redirect.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/";
    }

    @PostMapping("/price")
    public String price(@RequestParam String medicineId, @RequestParam long priceMinor, RedirectAttributes redirect) {
        try {
            redirect.addFlashAttribute("message", service.publishPrice(medicineId.trim(), priceMinor));
        } catch (IllegalArgumentException e) {
            redirect.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/";
    }
}

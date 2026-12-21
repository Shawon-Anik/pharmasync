package com.pharmasync.branch.web;

import com.pharmasync.branch.core.SaleRejectedException;
import com.pharmasync.branch.service.BranchService;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** The counter screen of the branch (FR3). Every action reports back with a message. */
@Controller
public class CounterController {

    private final BranchService service;

    public CounterController(BranchService service) {
        this.service = service;
    }

    @GetMapping("/")
    public String home(Model model) {
        model.addAttribute("view", service.snapshot());
        return "counter";
    }

    @PostMapping("/sell")
    public String sell(@RequestParam String medicineId,
                       @RequestParam long quantity,
                       @RequestParam(required = false) String prescriber,
                       @RequestParam(required = false) String patient,
                       @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate prescriptionDate,
                       RedirectAttributes redirect) {
        try {
            redirect.addFlashAttribute("message", service.sell(medicineId, quantity, prescriber, patient, prescriptionDate));
        } catch (SaleRejectedException | IllegalArgumentException e) {
            redirect.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/";
    }

    @PostMapping("/receive")
    public String receive(@RequestParam String medicineId,
                          @RequestParam String batchId,
                          @RequestParam String batchNumber,
                          @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate expiry,
                          @RequestParam long quantity,
                          RedirectAttributes redirect) {
        try {
            redirect.addFlashAttribute("message", service.receive(medicineId, batchId, batchNumber, expiry, quantity));
        } catch (IllegalArgumentException e) {
            redirect.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/";
    }

    @PostMapping("/count")
    public String count(@RequestParam String batchId,
                        @RequestParam long counted,
                        RedirectAttributes redirect) {
        try {
            redirect.addFlashAttribute("message", service.count(batchId, counted));
        } catch (IllegalArgumentException e) {
            redirect.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/";
    }

    @PostMapping("/sync")
    public String sync(RedirectAttributes redirect) {
        redirect.addFlashAttribute("message", service.sync());
        return "redirect:/";
    }
}

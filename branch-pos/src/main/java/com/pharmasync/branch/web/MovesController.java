package com.pharmasync.branch.web;

import com.pharmasync.branch.service.BranchService;
import java.time.LocalDate;
import java.util.function.Supplier;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Customer returns and branch-to-branch transfers. */
@Controller
public class MovesController {

    private final BranchService service;

    public MovesController(BranchService service) {
        this.service = service;
    }

    @GetMapping("/moves")
    public String page(Model model) {
        model.addAttribute("view", service.snapshot());
        return "moves";
    }

    @PostMapping("/return")
    public String returnSale(@RequestParam String batchId, @RequestParam long quantity,
                             RedirectAttributes redirect) {
        return act(() -> service.returnSale(batchId, quantity), redirect);
    }

    @PostMapping("/transfer-out")
    public String transferOut(@RequestParam String batchId, @RequestParam long quantity,
                              @RequestParam String toBranchId, RedirectAttributes redirect) {
        return act(() -> service.transferOut(batchId, quantity, toBranchId), redirect);
    }

    @PostMapping("/transfer-in")
    public String transferIn(@RequestParam String medicineId, @RequestParam String batchId,
                             @RequestParam String batchNumber,
                             @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate expiry,
                             @RequestParam long quantity, @RequestParam String fromBranchId,
                             RedirectAttributes redirect) {
        return act(() -> service.transferIn(medicineId, batchId, batchNumber, expiry, quantity, fromBranchId),
                redirect);
    }

    private String act(Supplier<String> action, RedirectAttributes redirect) {
        try {
            redirect.addFlashAttribute("message", action.get());
        } catch (IllegalArgumentException e) {
            redirect.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/moves";
    }
}

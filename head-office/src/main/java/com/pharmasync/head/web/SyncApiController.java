package com.pharmasync.head.web;

import com.pharmasync.common.sync.CentralUpdateDto;
import com.pharmasync.common.sync.SyncAck;
import com.pharmasync.common.sync.SyncBatch;
import com.pharmasync.head.service.HeadOfficeService;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** REST endpoints the branches call (FR4). Authentication for branch devices is added later. */
@RestController
@RequestMapping("/api/v1/sync")
public class SyncApiController {

    private final HeadOfficeService service;

    public SyncApiController(HeadOfficeService service) {
        this.service = service;
    }

    @PostMapping("/operations")
    public SyncAck receive(@RequestBody SyncBatch batch) {
        return service.receive(batch);
    }

    @GetMapping("/updates")
    public List<CentralUpdateDto> updates(@RequestParam(defaultValue = "0") long since) {
        return service.updatesSince(since);
    }
}

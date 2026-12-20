package com.hzx.market.controller;

import com.hzx.market.common.Api;
import com.hzx.market.service.TradeService;
import jakarta.servlet.http.HttpSession;
import org.springframework.web.bind.annotation.*;
import static com.hzx.market.config.SessionGuard.user;

@RestController
@RequestMapping("/admin/products")
public class InspectionController {
    private final TradeService service;

    public InspectionController(TradeService service) { this.service=service; }

    record Takedown(int version,String reason) {}

    @GetMapping
    public Api<?> inspect(HttpSession session,@RequestParam(defaultValue="1") int page) {
        return Api.ok(service.inspect(user(session),page));
    }

    @GetMapping("/{id}")
    public Api<?> detail(HttpSession session,@PathVariable long id) {
        return Api.ok(service.inspection(user(session),id));
    }

    @PostMapping("/{id}/takedown")
    public Api<?> takedown(HttpSession session,@PathVariable long id,@RequestBody Takedown body) {
        return Api.ok(service.takedown(user(session),id,body.version(),body.reason()));
    }
}

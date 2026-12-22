package com.hzx.market.controller;

import java.util.Map;
import jakarta.servlet.http.HttpSession;
import com.hzx.market.common.Api;
import com.hzx.market.service.TradeService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import static com.hzx.market.config.SessionGuard.user;

@RestController
@RequestMapping("/orders")
public class TradeController {
    private final TradeService service;
    public TradeController(TradeService service){this.service=service;}

    @PostMapping
    public ResponseEntity<Api<Map<String,Object>>> book(HttpSession session,@RequestBody TradeService.Booking input) {
        var result=service.submitBooking(user(session),input);
        return ResponseEntity.status(result.created()?201:200).body(Api.ok(result.order()));
    }

    @GetMapping("/booking")
    public Api<?> lookupBooking(HttpSession session,@RequestParam long productId,@RequestParam long slotId,
                                @RequestParam int version,@RequestParam String requestNo) {
        return Api.ok(service.lookupBooking(user(session),new TradeService.Booking(productId,slotId,version,requestNo)));
    }

    @GetMapping
    public Api<?> list(HttpSession session,@RequestParam(defaultValue="1") int page,@RequestParam(defaultValue="10") int size,
                       @RequestParam(required=false) String myRole,@RequestParam(required=false) String status) {
        return Api.ok(service.list(user(session),page,size,myRole,status));
    }

    @GetMapping("/{id}")
    public Api<?> detail(HttpSession session,@PathVariable long id) {
        return Api.ok(service.detail(user(session),id));
    }

    @PostMapping("/{id}/{action:cancel|confirm|disputes}")
    public Api<?> act(HttpSession session,@PathVariable long id,@PathVariable String action,
                      @RequestBody(required=false) TradeService.Action input) {
        return Api.ok(service.act(user(session),id,action,input));
    }

    @GetMapping("/{id}/messages")
    public Api<?> messages(HttpSession session,@PathVariable long id,@RequestParam(defaultValue="0") long afterId) {
        return Api.ok(service.messages(user(session),id,afterId));
    }

    @PostMapping("/{id}/messages")
    public Api<?> send(HttpSession session,@PathVariable long id,@RequestBody Map<String,String> input) {
        return Api.ok(service.send(user(session),id,input.get("body")));
    }
}

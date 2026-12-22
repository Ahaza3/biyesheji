package com.hzx.market.controller;

import com.hzx.market.common.Api;
import com.hzx.market.service.*;
import com.hzx.market.mapper.*;
import jakarta.servlet.http.HttpSession;
import org.springframework.web.bind.annotation.*;
import java.time.LocalDateTime;
import static com.hzx.market.config.SessionGuard.user;
import static com.hzx.market.common.Api.ok;
import static com.hzx.market.service.CommunityService.offset;

@RestController
public class CommunityController {
    private final CommunityService service;
    private final CommunityMapper db;
    private final TradeService trade;

    public CommunityController(CommunityService service,CommunityMapper db,TradeService trade){
        this.service=service;
        this.db=db;
        this.trade=trade;
    }
    record Decision(String result,String reason) {}
    record Limit(long throughId) {}

    @GetMapping("/disputes/{id}")
    public Api<?> dispute(HttpSession session,
            @PathVariable long id){
        long uid=user(session);
        return ok(service.summary(uid,id,false));
    }

    @GetMapping("/disputes/{id}/evidence")
    public Api<?> evidence(HttpSession session,
            @PathVariable long id,
            @RequestParam(defaultValue="1") int page){
        long uid=user(session);
        return ok(service.evidence(uid,id,false,page));
    }

    @PostMapping("/disputes/{id}/evidence")
    public Api<?> appendEvidence(HttpSession session,
            @PathVariable long id,
            @RequestBody CommunityService.Proof input){
        long uid=user(session);
        return ok(service.append(uid,id,input));
    }

    @GetMapping("/admin/disputes")
    public Api<?> disputes(HttpSession session,
            @RequestParam(required=false) String status,
            @RequestParam(defaultValue="1") int page){
        long uid=user(session);
        trade.requireAdmin(uid);
        return ok(db.disputes(uid,status,offset(page)));
    }

    @GetMapping("/admin/disputes/{id}")
    public Api<?> adminDispute(HttpSession session,
            @PathVariable long id){
        long uid=user(session);
        trade.requireAdmin(uid);
        return ok(service.summary(uid,id,true));
    }

    @PostMapping("/admin/disputes/{id}/claim")
    public Api<?> claim(HttpSession session,
            @PathVariable long id){
        long uid=user(session);
        trade.requireAdmin(uid);
        return ok(service.claim(uid,id));
    }

    @GetMapping("/admin/disputes/{id}/messages")
    public Api<?> messages(HttpSession session,
            @PathVariable long id,
            @RequestParam(defaultValue="0") long afterId){
        long uid=user(session);
        trade.requireAdmin(uid);
        return ok(service.messages(uid,id,afterId));
    }

    @GetMapping("/admin/disputes/{id}/evidence")
    public Api<?> adminEvidence(HttpSession session,
            @PathVariable long id,
            @RequestParam(defaultValue="1") int page){
        long uid=user(session);
        trade.requireAdmin(uid);
        return ok(service.evidence(uid,id,true,page));
    }

    @PostMapping("/admin/disputes/{id}/decision")
    public Api<?> decideDispute(HttpSession session,
            @PathVariable long id,
            @RequestBody Decision input){
        long uid=user(session);
        trade.requireAdmin(uid);
        return ok(service.decide(uid,id,input.result(),input.reason()));
    }

    @PostMapping("/orders/{id}/reviews")
    public Api<?> submitReview(HttpSession session,
            @PathVariable long id,
            @RequestBody CommunityService.Review input){
        long uid=user(session);
        return ok(service.review(uid,id,input));
    }

    @GetMapping("/users/{id}/reviews")
    public Api<?> publicReviews(@PathVariable long id,
            @RequestParam(required=false) String recipientRole,
            @RequestParam(defaultValue="false") boolean includeCredit,
            @RequestParam(defaultValue="1") int page){
        if(includeCredit)return ok(service.reviewPage(id,recipientRole,page));
        return ok(db.reviews(id,recipientRole,offset(page)));
    }

    @GetMapping("/notifications/unread-count")
    public Api<?> unreadCount(HttpSession session){
        long uid=user(session);
        return ok(service.counts(uid));
    }

    @GetMapping("/notifications")
    public Api<?> notifications(HttpSession session,
            @RequestParam(required=false) String category,
            @RequestParam(defaultValue="false") boolean unreadOnly,
            @RequestParam(defaultValue="1") int page){
        long uid=user(session);
        return ok(service.notifications(uid,category,unreadOnly,page));
    }

    @PostMapping("/notifications/{id}/read")
    public Api<?> readNotification(HttpSession session,
            @PathVariable long id){
        long uid=user(session);
        return ok(service.read(uid,id,id));
    }

    @PostMapping("/notifications/read-all")
    public Api<?> readAll(HttpSession session,
            @RequestBody Limit input){
        long uid=user(session);
        return ok(service.read(uid,null,input.throughId()));
    }
}

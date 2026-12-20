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
public class GovernanceController {
    private final GovernanceService service;
    private final GovernanceMapper db;
    private final TradeService trade;
    private final ProductMapper products;

    public GovernanceController(GovernanceService service,GovernanceMapper db,TradeService trade,ProductMapper products){
        this.service=service;
        this.db=db;
        this.trade=trade;
        this.products=products;
    }
    private Object audit(long id){
        var a=GovernanceService.one(db.audits(id,null,null,0));
        long pid=((Number)a.get("productId")).longValue();
        a.put("images",products.images(pid));
        a.put("history",db.audits(null,pid,null,0));
        return a;
    }

    private Object order(long id){
        var o=GovernanceService.one(db.orders(id,null,null,null,null,0));
        o.put("logs",db.logs(id));
        return o;
    }

    @PostMapping("/reports")
    public Api<?> report(HttpSession session,
            @RequestBody GovernanceService.Report input){
        long uid=user(session);
        return ok(service.report(uid,input));
    }

    @GetMapping("/me/reports")
    public Api<?> myReports(HttpSession session,
            @RequestParam(required=false) String status,
            @RequestParam(defaultValue="1") int page){
        long uid=user(session);
        return ok(db.reports(uid,null,status,null,offset(page)));
    }

    @GetMapping("/me/reports/{id}")
    public Api<?> myReport(HttpSession session,
            @PathVariable long id){
        long uid=user(session);
        return ok(service.reportDetail(uid,id));
    }

    @GetMapping("/me/penalties")
    public Api<?> penalties(HttpSession session,
            @RequestParam(defaultValue="1") int page){
        long uid=user(session);
        return ok(db.penalties(uid,null,offset(page)));
    }

    @GetMapping("/me/penalties/{id}")
    public Api<?> penalty(HttpSession session,
            @PathVariable long id){
        long uid=user(session);
        return ok(GovernanceService.one(db.penalties(uid,id,0)));
    }

    @PostMapping("/penalties/{id}/appeals")
    public Api<?> appeal(HttpSession session,
            @PathVariable long id,
            @RequestBody GovernanceService.Appeal input){
        long uid=user(session);
        return ok(service.appeal(uid,id,input));
    }

    @PostMapping("/products/{id}/resubmit")
    public Api<?> resubmit(HttpSession session,
            @PathVariable long id,
            @RequestBody ProductController.Version input){
        long uid=user(session);
        return ok(service.submit(uid,id,input.version()));
    }

    @GetMapping("/admin/reports")
    public Api<?> reports(HttpSession session,
            @RequestParam(required=false) String status,
            @RequestParam(required=false) String type,
            @RequestParam(defaultValue="1") int page){
        long uid=user(session);
        trade.requireAdmin(uid);
        return ok(db.reports(null,null,status,type,offset(page)));
    }

    @GetMapping("/admin/reports/{id}")
    public Api<?> reportDetail(HttpSession session,
            @PathVariable long id){
        long uid=user(session);
        trade.requireAdmin(uid);
        return ok(service.reportDetail(null,id));
    }

    @PostMapping("/admin/reports/{id}/decision")
    public Api<?> resolveReport(HttpSession session,
            @PathVariable long id,
            @RequestBody GovernanceService.Decision input){
        long uid=user(session);
        trade.requireAdmin(uid);
        return ok(service.resolve(uid,id,input));
    }

    @PostMapping("/admin/penalties")
    public Api<?> impose(HttpSession session,
            @RequestBody GovernanceService.Penalty input){
        long uid=user(session);
        trade.requireAdmin(uid);
        return ok(service.impose(uid,input));
    }

    @GetMapping("/admin/appeals")
    public Api<?> appeals(HttpSession session,
            @RequestParam(required=false) String status,
            @RequestParam(required=false) Long penaltyId,
            @RequestParam(defaultValue="1") int page){
        long uid=user(session);
        trade.requireAdmin(uid);
        return ok(db.appeals(null,penaltyId,status,offset(page)));
    }

    @GetMapping("/admin/appeals/{id}")
    public Api<?> appealDetail(HttpSession session,
            @PathVariable long id){
        long uid=user(session);
        trade.requireAdmin(uid);
        return ok(GovernanceService.one(db.appeals(id,null,null,0)));
    }

    @PostMapping("/admin/appeals/{id}/decision")
    public Api<?> decideAppeal(HttpSession session,
            @PathVariable long id,
            @RequestBody GovernanceService.Decision input){
        long uid=user(session);
        trade.requireAdmin(uid);
        return ok(service.decideAppeal(uid,id,input));
    }

    @GetMapping("/admin/product-audits")
    public Api<?> audits(HttpSession session,
            @RequestParam(required=false) String result,
            @RequestParam(required=false) Long productId,
            @RequestParam(defaultValue="1") int page){
        long uid=user(session);
        trade.requireAdmin(uid);
        return ok(db.audits(null,productId,result,offset(page)));
    }

    @GetMapping("/admin/product-audits/{id}")
    public Api<?> auditDetail(HttpSession session,
            @PathVariable long id){
        long uid=user(session);
        trade.requireAdmin(uid);
        return ok(audit(id));
    }

    @PostMapping("/admin/product-audits/{id}/decision")
    public Api<?> decideAudit(HttpSession session,
            @PathVariable long id,
            @RequestBody GovernanceService.Decision input){
        long uid=user(session);
        trade.requireAdmin(uid);
        return ok(service.audit(uid,id,input));
    }

    @GetMapping("/admin/stats")
    public Api<?> stats(HttpSession session,
            @RequestParam(required=false) LocalDateTime from,
            @RequestParam(required=false) LocalDateTime to){
        long uid=user(session);
        trade.requireAdmin(uid);
        return ok(db.stats(from,to));
    }

    @GetMapping("/admin/orders")
    public Api<?> orders(HttpSession session,
            @RequestParam(required=false) Long orderId,
            @RequestParam(required=false) String status,
            @RequestParam(required=false) String timeField,
            @RequestParam(required=false) LocalDateTime from,
            @RequestParam(required=false) LocalDateTime to,
            @RequestParam(defaultValue="1") int page){
        long uid=user(session);
        trade.requireAdmin(uid);
        return ok(db.orders(orderId,status,timeField,from,to,offset(page)));
    }

    @GetMapping("/admin/orders/{id}")
    public Api<?> orderDetail(HttpSession session,
            @PathVariable long id){
        long uid=user(session);
        trade.requireAdmin(uid);
        return ok(order(id));
    }
}

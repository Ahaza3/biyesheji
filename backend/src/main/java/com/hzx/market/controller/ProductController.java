package com.hzx.market.controller;

import com.hzx.market.common.Api;
import com.hzx.market.mapper.ProductMapper;
import com.hzx.market.service.ProductService;
import com.hzx.market.service.ProductService.*;
import jakarta.servlet.http.HttpSession;
import java.util.*;
import java.math.BigDecimal;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.HttpStatus;
import static com.hzx.market.common.Api.*;
import static com.hzx.market.config.SessionGuard.user;

@RestController
public class ProductController {
    private final ProductService service;
    private final ProductMapper products;

    public ProductController(ProductService service,ProductMapper products) {
        this.service=service;
        this.products=products;
    }

    @GetMapping("/categories")
    public Api<?> categories() {
        return ok(Map.of("categories",products.categories(),"scenes",ProductService.SCENES));
    }

    @GetMapping("/products")
    public Api<?> market(HttpSession session,@RequestParam(required=false) String keyword,
            @RequestParam(required=false) Long categoryId,@RequestParam(defaultValue="0") int scene,
            @RequestParam(required=false) BigDecimal minPrice,@RequestParam(required=false) BigDecimal maxPrice,
            @RequestParam(required=false) String conditionCode,@RequestParam(required=false) Long sellerId,
            @RequestParam(defaultValue="1") int page,@RequestParam(defaultValue="10") int size) {
        if(scene<0 || scene>=ProductService.SCENES.size()) throw error(400,"VALIDATION_FAILED","场景无效");
        return ok(service.read(new Query("market",(Long)session.getAttribute("uid"),null,keyword,categoryId,
            scene==0?null:ProductService.SCENES.get(scene),minPrice,maxPrice,conditionCode,sellerId,size,((long)page-1)*size)));
    }

    @GetMapping("/me/{scope:products|favorites|history}")
    public Api<?> mine(HttpSession session,@PathVariable String scope,@RequestParam(defaultValue="1") int page,
                       @RequestParam(defaultValue="10") int size) {
        return ok(service.read(new Query("products".equals(scope)?"mine":scope,user(session),null,null,null,null,
                null,null,null,null,size,((long)page-1)*size)));
    }

    @GetMapping("/products/{id}")
    public Api<?> detail(HttpSession session,@PathVariable long id) {
        return ok(service.read(new Query("market",(Long)session.getAttribute("uid"),id,null,null,null,null,null,null,null,1,0)));
    }

    @GetMapping("/me/products/{id}")
    public Api<?> own(HttpSession session,@PathVariable long id) {
        return ok(service.read(new Query("mine",user(session),id,null,null,null,null,null,null,null,1,0)));
    }

    @PostMapping("/products/{id}/views")
    public Api<?> view(HttpSession session,@PathVariable long id) {
        return ok(service.behavior((Long)session.getAttribute("uid"),id,"view"));
    }

    @GetMapping("/feed")
    public Api<?> feed(HttpSession session,@RequestParam(defaultValue="PERSONAL") String channel,
            @RequestParam(defaultValue="0") int scene,@RequestParam(defaultValue="1") int page,
            @RequestParam(defaultValue="10") int size){
        if(scene<0||scene>=ProductService.SCENES.size()||page<1||size<1||size>50||
                !Set.of("PERSONAL","HOT","LATEST").contains(channel))
            throw error(400,"VALIDATION_FAILED","请检查栏目、场景或分页");
        var items=products.feed((Long)session.getAttribute("uid"),channel,
                scene==0?null:ProductService.SCENES.get(scene),size,(page-1L)*size);
        return ok(Map.of("items",items,"batchNo",UUID.randomUUID().toString(),
                "mode",items.isEmpty()?"EMPTY":items.get(0).get("mode"),
                "total",items.isEmpty()?0:items.get(0).get("total")));
    }

    record Impression(long productId,int position) {}
    record Exposure(String batchNo,String channel,List<Impression> items) {}

    @PostMapping("/exposures")
    @org.springframework.transaction.annotation.Transactional
    public Api<?> exposures(HttpSession session,@RequestBody Exposure input) {
        String batch=required(input.batchNo(),64,"展示批次");
        if(input.items()==null || input.items().size()>50)
            throw error(400,"VALIDATION_FAILED","展示数量无效");
        String channel=input.channel()==null?"MARKET":input.channel();
        if(!Set.of("PERSONAL","HOT","LATEST","MARKET").contains(channel))throw error(400,"VALIDATION_FAILED","栏目无效");
        int accepted=0;
        for(var item:input.items()) {
            if(item==null || item.position()<1) throw error(400,"VALIDATION_FAILED","展示位置无效");
            accepted+=products.expose((Long)session.getAttribute("uid"),item.productId(),item.position(),batch,channel);
        }
        return ok(Map.of("acceptedCount",accepted));
    }

    @PutMapping("/me/favorites/{id}")
    public Api<?> favorite(HttpSession session,@PathVariable long id) {
        return ok(service.behavior(user(session),id,"favorite"));
    }

    @DeleteMapping("/me/favorites/{id}")
    public Api<?> remove(HttpSession session,@PathVariable long id) {
        return ok(service.behavior(user(session),id,"remove"));
    }

    @PostMapping("/products")
    @ResponseStatus(HttpStatus.CREATED)
    public Api<?> publish(HttpSession session,@RequestBody Draft draft) {
        return ok(service.save(user(session),null,draft));
    }

    @PatchMapping("/products/{id}")
    public Api<?> patch(HttpSession session,@PathVariable long id,
                        @RequestBody com.fasterxml.jackson.databind.node.ObjectNode fields) {
        return ok(service.patch(user(session),id,fields,false));
    }

    @PutMapping("/products/{id}/slots")
    public Api<?> slots(HttpSession session,@PathVariable long id,
                        @RequestBody com.fasterxml.jackson.databind.node.ObjectNode fields) {
        return ok(service.patch(user(session),id,fields,true));
    }

    @PutMapping("/products/{id}")
    public Api<?> edit(HttpSession session,@PathVariable long id,@RequestBody Draft draft) {
        return ok(service.save(user(session),id,draft));
    }

    record Version(Integer version) {}

    @PostMapping("/products/{id}/{action:pause|relist}")
    public Api<?> pause(HttpSession session,@PathVariable long id,@PathVariable String action,@RequestBody Version body) {
        return ok(service.pause(user(session),id,body.version(),"pause".equals(action)));
    }
}

package com.hzx.market.controller;

import com.hzx.market.common.Api;
import com.hzx.market.mapper.AccountMapper;
import com.hzx.market.mapper.ProductMapper;
import com.hzx.market.mapper.TradeMapper;
import com.hzx.market.service.*;
import jakarta.servlet.http.*;
import org.springframework.http.*;
import org.springframework.core.io.FileSystemResource;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import java.util.*;
import java.io.IOException;
import static com.hzx.market.common.Api.*;
import static com.hzx.market.config.SessionGuard.*;

@RestController
public class AccountController {
    private final AccountService accounts;
    private final AccountMapper mapper;
    private final ImageStore images;

    private final ProductMapper products;
    private final TradeMapper trades;
    private final com.hzx.market.mapper.CommunityMapper community;
    public AccountController(AccountService accounts,AccountMapper mapper,ImageStore images,ProductMapper products,
                             TradeMapper trades, com.hzx.market.mapper.CommunityMapper community) {
        this.community=community;
        this.trades=trades;
        this.products=products;
        this.accounts=accounts;
        this.mapper=mapper;
        this.images=images;
    }

    @GetMapping("/me")
    public Api<?> me(HttpSession session) {
        Long id=(Long) session.getAttribute("uid");
        Map<String,Object> data=id==null ? new HashMap<>() : accounts.profile(id);
        data.put("loggedIn",id!=null);
        data.put("csrfToken",token(session));
        return ok(data);
    }

    @PostMapping("/auth/register")
    @ResponseStatus(HttpStatus.CREATED)
    public Api<?> register(@RequestBody AccountService.Login input) {
        return ok(accounts.register(input));
    }

    @PostMapping("/auth/login")
    public Api<?> login(@RequestBody AccountService.Login input,HttpServletRequest req) {
        long id=accounts.authenticate(input);
        req.getSession().invalidate();
        HttpSession session=req.getSession(true);
        session.setAttribute("uid",id);
        return me(session);
    }

    @PostMapping("/auth/logout")
    public Api<?> logout(HttpSession session) {
        session.invalidate();
        return ok(Map.of("signedOut",true));
    }

    record Verification(String studentNo,String realName) {}

    @PostMapping("/me/verification")
    public Api<?> verify(@RequestBody Verification input,HttpSession session) {
        accounts.verify(user(session),input.studentNo(),input.realName());
        return me(session);
    }

    @PatchMapping("/me")
    public Api<?> edit(@RequestBody Map<String,String> fields,HttpSession session) {
        long uid=user(session);
        if(fields.get("avatarKey")!=null) images.find(fields.get("avatarKey"));
        return ok(accounts.edit(uid,fields));
    }

    @GetMapping("/users/{id}")
    public Api<?> profile(@PathVariable long id) {
        return ok(accounts.publicProfile(id));
    }

    @PostMapping("/uploads")
    @ResponseStatus(HttpStatus.CREATED)
    public Api<?> upload(@RequestParam MultipartFile file,@RequestParam String purpose,HttpSession session) throws IOException {
        String key=images.save(user(session),purpose,file);
        return ok(Map.of("fileKey",key,"previewUrl","/api/files/"+key));
    }

    @GetMapping(value="/files/{key}",produces="image/png")
    public FileSystemResource image(@PathVariable String key,HttpSession session,
                                    @RequestParam(required=false) Long orderId,
                                    @RequestParam(required=false) Long inspectionId) {
        Long uid=(Long)session.getAttribute("uid");
        boolean allowed=orderId!=null ? uid!=null && trades.snapshotAccess(orderId,uid,key)
                : (uid!=null && key.startsWith(uid+"-")) || mapper.publicAvatar(key) || products.visibleImage(key);
        if(!allowed && uid!=null && "ADMIN".equals(accounts.profile(uid).get("role")))
            allowed=inspectionId==null?community.canRead(uid,key):products.inspectionImage(inspectionId,key);
        if(!allowed)
            throw error(404,"UNAVAILABLE","图片不可用");
        return new FileSystemResource(images.find(key));
    }
}

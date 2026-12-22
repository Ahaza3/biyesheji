package com.hzx.market.service;

import com.hzx.market.mapper.AccountMapper;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import static com.hzx.market.common.Api.*;

@Service
public class AccountService {
    private final AccountMapper accounts;
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
    private final String dummy = encoder.encode(java.util.UUID.randomUUID().toString());

    private final com.hzx.market.mapper.CommunityMapper events;
    public AccountService(AccountMapper accounts,com.hzx.market.mapper.CommunityMapper events) {
        this.accounts=accounts;
        this.events=events;
    }

    public record Login(String username, String password) {}

    @Transactional
    public Map<String,Object> register(Login input) {
        String name = required(input.username(),64,"用户名");
        String password = input.password();
        if (name.matches(".*\\s.*") || password == null || password.isBlank() || password.length()<6
                || password.getBytes(StandardCharsets.UTF_8).length>72)
            throw error(400,"VALIDATION_FAILED","用户名不能含空格，密码至少 6 位且最多 72 字节");
        try {
            accounts.register(name,encoder.encode(password));
        } catch (DuplicateKeyException e) {
            throw error(409,"USERNAME_TAKEN","用户名已被使用");
        }
        long id=accounts.credentials(name).id();
        events.notice(id,"SYSTEM","ACCOUNT",id,"欢迎来到拾集","在个人中心完成校园认证后即可发布与预约闲置。","WELCOME:"+id);
        return Map.of("userId",String.valueOf(id),"nickname","新同学");
    }

    public long authenticate(Login input) {
        var row = accounts.credentials(required(input.username(),64,"用户名"));
        String password = input.password();
        if (password==null || password.getBytes(StandardCharsets.UTF_8).length>72 ||
                !encoder.matches(password, row==null ? dummy : row.passwordHash()) || row==null)
            throw error(401,"INVALID_LOGIN","用户名或密码错误");
        return row.id();
    }

    public Map<String,Object> profile(long id) {
        var row = accounts.profile(id);
        if (row == null) throw error(404,"UNAVAILABLE","用户不存在");
        // Never mutate the row retained by MyBatis in the current transaction.
        var p = new java.util.HashMap<>(row);
        for (String key : new String[]{"verified","tradeRestricted"})
            p.put(key, ((Number)p.get(key)).intValue()!=0);
        if (p.get("avatarKey")!=null) p.put("avatarUrl","/api/files/"+p.get("avatarKey"));
        return p;
    }

    public Map<String,Object> publicProfile(long id) {
        var p=profile(id);
        p.keySet().removeAll(java.util.Set.of("role","tradeRestricted","avatarKey"));
        p.put("credit",creditAt(id,null));
        return p;
    }

    Map<String,Map<String,Object>> creditAt(long id,java.time.LocalDateTime cutoff){
        return Map.of("overall",accounts.creditAt(id,null,cutoff),
                "buyer",accounts.creditAt(id,"BUYER",cutoff),"seller",accounts.creditAt(id,"SELLER",cutoff));
    }

    @Transactional
    public void verify(long uid, String studentNo, String realName) {
        Long student = accounts.student(required(studentNo,32,"学号"),required(realName,64,"姓名"));
        if (student==null) throw error(400,"STUDENT_MISMATCH","姓名与模拟学籍不匹配");
        try {
            if (accounts.verify(uid,student)!=1) throw error(409,"ALREADY_VERIFIED","当前账号无法重复认证");
        } catch (DuplicateKeyException e) {
            throw error(409,"STUDENT_BOUND","该学籍已绑定");
        }
    }

    @Transactional
    public Map<String,Object> edit(long uid, Map<String,String> fields) {
        if (fields.isEmpty() || !java.util.Set.of("nickname","bio","avatarKey").containsAll(fields.keySet()))
            throw error(400,"VALIDATION_FAILED","仅可修改昵称、头像与简介");
        accounts.lock(uid);
        var p=profile(uid);
        String name=required(fields.getOrDefault("nickname",(String)p.get("nickname")),40,"昵称");
        String bio=fields.getOrDefault("bio",(String)p.get("bio"));
        if (bio!=null && bio.length()>300) throw error(400,"VALIDATION_FAILED","简介最多 300 字");
        String avatar=fields.getOrDefault("avatarKey",(String)p.get("avatarKey"));
        if(avatar!=null) ImageStore.checkOwner(uid,"AVATAR",avatar);
        accounts.update(uid,name,bio,avatar);
        return profile(uid);
    }
}

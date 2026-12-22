package com.hzx.market.mapper;

import org.apache.ibatis.annotations.*;
import java.util.Map;

@Mapper
public interface AccountMapper {
    record Credentials(long id, String passwordHash) {}

    @Select("SELECT id,password_hash FROM account WHERE username=#{name}")
    Credentials credentials(String name);

    @Insert("INSERT INTO account(username,password_hash,nickname) VALUES(#{name},#{hash},'新同学')")
    void register(String name, String hash);

    @Select("""
        SELECT CAST(id AS CHAR) id, nickname, avatar_key AS avatarKey, bio, role,
               student_id IS NOT NULL AS verified,
               EXISTS(SELECT 1 FROM penalty p WHERE p.user_id=a.id AND revoked_at IS NULL
                 AND starts_at<=NOW(3) AND (current_type='PERMANENT' OR
                 (current_type='TEMP' AND ends_at>NOW(3)))) AS tradeRestricted
        FROM account a WHERE id=#{id}
        """)
    Map<String,Object> profile(long id);

    @Select("SELECT id FROM campus_student WHERE student_no=#{studentNo} AND BINARY real_name=#{realName}")
    Long student(String studentNo, String realName);

    @Update("""
        UPDATE account SET student_id=#{student},verified_at=NOW(3)
        WHERE id=#{uid} AND role='USER' AND student_id IS NULL
        """)
    int verify(long uid, long student);

    @Select("SELECT id FROM account WHERE id=#{id} FOR UPDATE")
    Long lock(long id);

    @Update("UPDATE account SET nickname=#{nickname}, bio=#{bio}, avatar_key=#{avatar} WHERE id=#{id}")
    int update(long id,String nickname,String bio,String avatar);

    @Select("""
        SELECT COUNT(*) count, ROUND(AVG(stars),2) average FROM review r JOIN trade_order o ON o.id=r.order_id
        WHERE r.recipient_id=#{id} AND
        """ + CommunityMapper.PUBLIC_REVIEW_AT + """
         AND (#{role} IS NULL OR recipient_role=#{role})
        """)
    Map<String,Object> creditAt(long id, String role, java.time.LocalDateTime cutoff);

    default Map<String,Object> credit(long id,String role){
        return creditAt(id,role,null);
    }

    @Select("SELECT EXISTS(SELECT 1 FROM account WHERE avatar_key=#{key})")
    boolean publicAvatar(String key);
}

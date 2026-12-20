package com.hzx.market.service;

import com.hzx.market.mapper.TradeMapper;
import org.springframework.scheduling.annotation.*;
import org.springframework.stereotype.Component;
import org.slf4j.LoggerFactory;

@Component
@EnableScheduling
public class DeadlineTask {
    private final TradeMapper mapper;
    private final TradeService service;
    private final CommunityService community;
    private final com.hzx.market.mapper.CommunityMapper reviews;
    public DeadlineTask(TradeMapper mapper,TradeService service,CommunityService community,com.hzx.market.mapper.CommunityMapper reviews){
        this.reviews=reviews;
        this.community=community;
        this.mapper=mapper;
        this.service=service;
    }

    @Scheduled(initialDelay=10000,fixedDelay=30000)
    public void process() {

        for(long id:mapper.due()) {
            try {service.expire(id);}
            catch(RuntimeException failure){LoggerFactory.getLogger(getClass()).error("Order {} timeout failed",id,failure);}
        }
    }

    @Scheduled(initialDelay=10000,fixedDelay=30000)
    public void publishReviews(){
        for(long id:reviews.due()){
            try {community.publishDue(id);}
            catch(RuntimeException failure){LoggerFactory.getLogger(getClass()).error("Review {} publication failed",id,failure);}
        }
    }
}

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
    public DeadlineTask(TradeMapper mapper,TradeService service){this.mapper=mapper;this.service=service;}

    @Scheduled(initialDelay=10000,fixedDelay=30000)
    public void process() {
        for(long id:mapper.due()) {
            try {service.expire(id);}
            catch(RuntimeException failure){LoggerFactory.getLogger(getClass()).error("Order {} timeout failed",id,failure);}
        }
    }
}

package com.sky.controller.admin;

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.sky.service.PurchaseStatisticsService;
import com.sky.result.Result;
import com.sky.vo.PurchaseStatisticsVO;
//import io.swagger.annotations.Api;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;

@RestController
@RequestMapping("/admin/purchase")
//@Api(tags = "数据统计相关接口")
@Slf4j
public class PurchaseStatistic {

    @Autowired
    private  PurchaseStatisticsService purchaseStatisticsService;

    @GetMapping("/purchase/stat")
    @SaCheckPermission("purchase:stat")
    public Result<PurchaseStatisticsVO> getPurchaseStat(
                                                        @RequestParam("startTime")
                                                        @DateTimeFormat(pattern = "yyyy-MM-dd HH:mm:ss")
                                                        LocalDateTime startTime,

                                                        @RequestParam("endTime")
                                                            @DateTimeFormat(pattern = "yyyy-MM-dd HH:mm:ss")
                                                            LocalDateTime endTime)
    {
        PurchaseStatisticsVO vo = purchaseStatisticsService.getPurchaseStat(startTime,endTime);
        return Result.success(vo);
    }


}

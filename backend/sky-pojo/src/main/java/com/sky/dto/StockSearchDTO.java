package com.sky.dto;

import lombok.Data;

@Data
public class StockSearchDTO {
    private String keyword;
    private Long pageNum;
    private Long pageSize;
}
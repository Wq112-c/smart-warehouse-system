package com.sky.mapper;

import com.sky.entity.StockRecord;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface StockRecordMapper {
    @Insert("INSERT INTO stock_record(goods_id, type, num, stock_before, stock_after, operator, remark, create_time) " +
            "VALUES(#{goodsId}, #{type}, #{num}, #{stockBefore}, #{stockAfter}, #{operator}, #{remark}, #{createTime})")
    void insert(StockRecord record);


    //【新增】根据商品id，查询该商品全部出入库流水，按时间倒序（最新记录在最上面）
    @Select("SELECT id, goods_id, type, num, stock_before, stock_after, operator, remark, create_time " +
            "FROM stock_record WHERE goods_id = #{goodsId} ORDER BY create_time DESC")
    List<StockRecord> selectRecordByGoodsId(Long goodsId);
}

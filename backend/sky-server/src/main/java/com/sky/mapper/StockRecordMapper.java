package com.sky.mapper;

import com.sky.entity.StockRecord;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

@Mapper
public interface StockRecordMapper {
    @Insert("INSERT INTO stock_record(goods_id, type, num, stock_before, stock_after, operator, remark, create_time) " +
            "VALUES(#{goodsId}, #{type}, #{num}, #{stockBefore}, #{stockAfter}, #{operator}, #{remark}, #{createTime})")
    int insert(StockRecord record);

    // 手工接口每单只有一行。重复键仅等待原事务，不覆盖原操作人、请求内容或库存快照。
    @Insert("INSERT INTO stock_record(business_source, business_no, line_no, goods_id, type, num, "
            + "stock_before, stock_after, operator, remark, create_time) "
            + "VALUES ('MANUAL', #{requestId}, 1, #{r.goodsId}, #{r.type}, #{r.num}, 0, 0, "
            + "#{r.operator}, #{r.remark}, #{r.createTime}) ON DUPLICATE KEY UPDATE id = id")
    void reserveManual(@Param("requestId") String requestId, @Param("r") StockRecord record);

    @Select("SELECT id, goods_id AS goodsId, type, num, stock_before AS stockBefore, stock_after AS stockAfter, "
            + "operator, remark FROM stock_record "
            + "WHERE business_source = 'MANUAL' AND business_no = #{requestId} AND line_no = 1 FOR UPDATE")
    StockRecord lockManual(@Param("requestId") String requestId);

    @Update("UPDATE stock_record SET stock_before = #{stockBefore}, stock_after = #{stockAfter} "
            + "WHERE id = #{id} AND business_source = 'MANUAL' AND stock_before = 0 AND stock_after = 0")
    int finishManual(StockRecord record);


    //【新增】根据商品id，查询该商品全部出入库流水，按时间倒序（最新记录在最上面）
    @Select("SELECT id, goods_id, type, num, stock_before, stock_after, operator, remark, create_time " +
            "FROM stock_record WHERE goods_id = #{goodsId} ORDER BY create_time DESC")
    List<StockRecord> selectRecordByGoodsId(Long goodsId);
}

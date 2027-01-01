package com.sky.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.sky.entity.UserOrders;
import com.sky.vo.OrderDetailVO;
import com.sky.vo.OrderSummaryVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface UserOrdersMapper extends BaseMapper<UserOrders> {

    // 仅主表参与分页。创建时间相同的订单按 ID 排序，避免翻页时重复或遗漏。
    @Select("<script>"
            + "SELECT id, order_number, total_amount, status, create_time FROM user_orders "
            + "<if test='userId != null'>WHERE user_id = #{userId} </if>"
            + "ORDER BY create_time DESC, id DESC"
            + "</script>")
    Page<OrderSummaryVO> selectSummaryPage(Page<OrderSummaryVO> page, @Param("userId") Long userId);

    @Select("SELECT id, order_number, user_id, supplier_id, consignee, phone, address, remark, status, total_amount "
            + "FROM user_orders WHERE id = #{id}")
    OrderDetailVO selectDetailHeader(@Param("id") Long id);
}

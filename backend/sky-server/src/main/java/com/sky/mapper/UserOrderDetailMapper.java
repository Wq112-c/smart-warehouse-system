package com.sky.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.sky.entity.UserOrderDetail;
import com.sky.vo.UserOrderDetailVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface UserOrderDetailMapper extends BaseMapper<UserOrderDetail> {

    // 单笔详情按物料主键补名称，物料删除后仍保留原成交单价、数量和小计。
    @Select("SELECT d.material_id, m.material_name, d.num, d.price, d.subtotal "
            + "FROM user_order_detail d LEFT JOIN material m ON m.id = d.material_id "
            + "WHERE d.order_id = #{orderId} ORDER BY d.id")
    List<UserOrderDetailVO> selectItemsByOrderId(@Param("orderId") Long orderId);
}

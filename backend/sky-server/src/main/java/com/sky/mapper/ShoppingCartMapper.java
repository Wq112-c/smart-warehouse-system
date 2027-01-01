package com.sky.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.sky.entity.ShoppingCart;
import com.sky.entity.UserOrderDetailItem;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

import java.util.List;

@Mapper
public interface ShoppingCartMapper extends BaseMapper<ShoppingCart> {
    // 在同一条写入语句内筛选有效物料并取价。命中唯一键时保留首次参考价。
    // 数量超限时让正数 CHECK 拒绝整条语句，版本和时间也不会变化。
    @Insert("INSERT INTO shopping_cart (user_id, material_id, num, price, version, create_time, update_time) "
            + "SELECT #{userId}, m.id, #{delta}, m.unit_price, 0, NOW(), NOW() FROM material m "
            + "WHERE m.id = #{materialId} AND m.status = #{enabled} AND m.unit_price >= 0 "
            + "ON DUPLICATE KEY UPDATE "
            + "num = IF(num <= 2147483647 - #{delta}, num + #{delta}, 0), "
            + "version = version + 1, update_time = NOW()")
    int increment(@Param("userId") long userId, @Param("materialId") long materialId,
                  @Param("delta") int delta, @Param("enabled") int enabled);

    // 绝对值覆盖必须匹配本人读到的版本。加购也会使旧版本失效。
    @Update("UPDATE shopping_cart SET num = #{num}, version = version + 1, update_time = NOW() "
            + "WHERE id = #{cartId} AND user_id = #{userId} AND version = #{version} "
            + "AND EXISTS (SELECT 1 FROM material m WHERE m.id = shopping_cart.material_id "
            + "AND m.status = #{enabled} AND m.unit_price >= 0)")
    int updateNumIfCurrent(@Param("cartId") long cartId, @Param("userId") long userId,
                           @Param("num") int num, @Param("version") int version, @Param("enabled") int enabled);

    @Delete("<script>DELETE FROM shopping_cart WHERE user_id = #{userId} AND ("
            + "<foreach collection='items' item='line' separator=' OR '>"
            + "(id = #{line.cartId} AND material_id = #{line.goodsId} AND num = #{line.num})"
            + "</foreach>)</script>")
    int deleteCheckedOut(@Param("userId") long userId, @Param("items") List<UserOrderDetailItem> items);
}
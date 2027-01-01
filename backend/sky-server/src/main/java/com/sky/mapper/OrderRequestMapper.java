package com.sky.mapper;

import lombok.Data;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface OrderRequestMapper {
    // 只在请求表处理复合主键冲突。重复请求等到前一事务结束，不改写原摘要或结果。
    @Insert("INSERT INTO user_order_request(user_id, request_id, request_hash) "
            + "VALUES (#{userId}, #{requestId}, #{hash}) ON DUPLICATE KEY UPDATE request_id = request_id")
    void claim(@Param("userId") long userId, @Param("requestId") String requestId, @Param("hash") byte[] hash);

    @Select("SELECT request_hash AS requestHash, order_id AS orderId FROM user_order_request "
            + "WHERE user_id = #{userId} AND request_id = #{requestId} FOR UPDATE")
    StoredRequest lockResult(@Param("userId") long userId, @Param("requestId") String requestId);

    @Update("UPDATE user_order_request SET order_id = #{orderId} "
            + "WHERE user_id = #{userId} AND request_id = #{requestId} AND order_id IS NULL")
    int complete(@Param("userId") long userId, @Param("requestId") String requestId, @Param("orderId") long orderId);

    @Data
    class StoredRequest {
        private byte[] requestHash;
        private Long orderId;
    }
}

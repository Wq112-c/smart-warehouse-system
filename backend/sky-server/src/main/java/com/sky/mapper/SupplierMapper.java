package com.sky.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.sky.entity.Supplier;
import com.sky.enumeration.OperationType;
import com.sky.vo.SupplierVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import com.sky.annotation.AutoFill;

import java.util.List;

@Mapper
public interface SupplierMapper extends BaseMapper<Supplier> {

    List<SupplierVO> list();//直接显示表

    @Select("SELECT id, status FROM supplier WHERE id = #{id} FOR SHARE")
    @Options(timeout = 2)
    Supplier selectByIdForShare(@Param("id") Long id);
}

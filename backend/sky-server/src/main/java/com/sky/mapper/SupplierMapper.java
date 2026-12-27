package com.sky.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.sky.entity.Supplier;
import com.sky.enumeration.OperationType;
import com.sky.vo.SupplierVO;
import org.apache.ibatis.annotations.Mapper;
import com.sky.annotation.AutoFill;

import java.util.List;

@Mapper
public interface SupplierMapper extends BaseMapper<Supplier> {

    List<SupplierVO> list();//直接显示表

}

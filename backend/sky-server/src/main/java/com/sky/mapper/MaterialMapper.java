package com.sky.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.sky.entity.Material;
import com.sky.vo.MaterialVO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

@Mapper
public interface MaterialMapper extends BaseMapper<Material> {
     List<MaterialVO> list();//直接显示表
}

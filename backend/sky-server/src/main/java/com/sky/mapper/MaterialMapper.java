package com.sky.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.sky.entity.Material;
import com.sky.vo.MaterialVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface MaterialMapper extends BaseMapper<Material> {
     List<MaterialVO> list();//直接显示表

    @Select({"<script>",
            "SELECT id, status, unit_price FROM material WHERE id IN",
            "<foreach collection='ids' item='id' open='(' separator=',' close=')'>#{id}</foreach>",
            "ORDER BY id ASC FOR SHARE",
            "</script>"})
    @Options(timeout = 2)
    List<Material> selectByIdsForShare(@Param("ids") List<Long> ids);
}

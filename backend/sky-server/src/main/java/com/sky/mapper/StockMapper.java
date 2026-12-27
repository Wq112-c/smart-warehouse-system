package com.sky.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.sky.dto.StockSearchDTO;
import com.sky.entity.Stock;
import com.sky.vo.StockStatisticsVO;
import com.sky.vo.StockVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface StockMapper extends BaseMapper<Stock> {

    // 根据id查库存
    Stock select(Long goodsId);

    int updateStockWithVersion(Stock stock);

    //【修改这里：联表查询，带出material_name】
    @Select("SELECT s.id, s.goods_id goodsId, s.quantity, s.version, s.warn_num warnNum, s.create_time createTime, s.update_time updateTime, m.material_name materialName " +
            "FROM stock s " +
            "LEFT JOIN material m ON s.goods_id = m.id")
    List<Stock> selectAllStock();

    // 查询所有库存，并且判断是否预警（这个不动）
    @Select("select id stockId,goods_id goodsId,stock_num stockNum,warn_num warnNum from stock")
    List<StockStatisticsVO> selectStockList();

    // 单独查询【所有预警的商品】，只拿出预警的数据（这个不动）
    @Select("select id stockId,goods_id goodsId,stock_num stockNum,warn_num warnNum from stock where stock_num <= warn_num")
    List<StockStatisticsVO> selectWarnStockList();

    IPage<StockVO> selectStockPage(Page<StockVO> page, @Param("dto") StockSearchDTO dto);
}


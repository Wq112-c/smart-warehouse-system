package com.sky.controller.shoppingCart;

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.sky.dto.CartAddDTO;
import com.sky.dto.CartUpdateNumDTO;
import com.sky.result.Result;
import com.sky.service.ShoppingCartService;
import com.sky.vo.CartVO;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/cart")
@SaCheckPermission("cart:manage")
public class ShoppingCartController {
    @Autowired
    private ShoppingCartService shoppingCartService;

    // 单次请求超过 INT 时，反序列化已经失败，无法进入服务层的累加上限检查。
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public Result<Void> invalidCartRequest() {
        return Result.error("购物车请求格式错误，请检查 ID 和版本，数量应为正整数，上限为 " + Integer.MAX_VALUE);
    }

    @PostMapping("/add")
    public Result<Void> add(@RequestBody CartAddDTO dto) {
        shoppingCartService.addCart(dto.getMaterialId(), dto.getNum(), dto.getPrice());
        return Result.success();
    }

    @PostMapping("/updateNum")
    public Result<Integer> updateNum(@RequestBody CartUpdateNumDTO dto) {
        return Result.success(shoppingCartService.updateNum(dto.getCartId(), dto.getNum(), dto.getVersion()));
    }

    @DeleteMapping("/{id}")
    public Result<Void> removeOne(@PathVariable Long id) {
        shoppingCartService.removeOne(id);
        return Result.success();
    }

    @DeleteMapping("/batch")
    public Result<Void> removeBatch(@RequestBody List<Long> ids) {
        shoppingCartService.removeBatch(ids);
        return Result.success();
    }

    @GetMapping("/list")
    public Result<List<CartVO>> list() {
        return Result.success(shoppingCartService.listCart());
    }
}
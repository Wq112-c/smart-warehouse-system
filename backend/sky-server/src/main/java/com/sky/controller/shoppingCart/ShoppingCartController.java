package com.sky.controller.shoppingCart;

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.sky.dto.CartAddDTO;
import com.sky.dto.CartUpdateNumDTO;
import com.sky.result.Result;
import com.sky.service.ShoppingCartService;
import com.sky.vo.CartVO;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/cart")
@SaCheckPermission("cart:manage")
public class ShoppingCartController {
    @Autowired
    private ShoppingCartService shoppingCartService;

    @PostMapping("/add")
    public Result<Void> add(@RequestBody CartAddDTO dto) {
        shoppingCartService.addCart(dto.getMaterialId(), dto.getNum(), dto.getPrice());
        return Result.success();
    }

    @PostMapping("/updateNum")
    public Result<Void> updateNum(@RequestBody CartUpdateNumDTO dto) {
        shoppingCartService.updateNum(dto.getCartId(), dto.getNum());
        return Result.success();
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
package com.sky.exception;

/**
 * 账号已存在异常
 */
public class AccountAlreadyExistsException extends BaseException {

    public AccountAlreadyExistsException(String msg) {
        super(msg);
    }

}

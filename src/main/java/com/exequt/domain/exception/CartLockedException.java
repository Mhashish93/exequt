package com.exequt.domain.exception;

import java.util.UUID;

public class CartLockedException extends RuntimeException {

    public CartLockedException(UUID cartId) {
        super("Cart " + cartId + " is locked and cannot be modified");
    }
}

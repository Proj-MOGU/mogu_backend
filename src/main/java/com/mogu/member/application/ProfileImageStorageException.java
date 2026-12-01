package com.mogu.member.application;

public class ProfileImageStorageException extends RuntimeException {
    public ProfileImageStorageException() {
        super("Profile image storage operation failed");
    }
}

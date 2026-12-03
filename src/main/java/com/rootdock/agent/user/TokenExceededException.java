package com.rootdock.agent.user;

public class TokenExceededException extends RuntimeException {
    public TokenExceededException() { super("Token balance exceeded"); }
}

package com.omiranimsath.lootdrop.queue;

/** Processes the body of one queue message. Throwing means "failed, deliver it again later". */
@FunctionalInterface
public interface MessageHandler {

    void handle(String body) throws Exception;
}

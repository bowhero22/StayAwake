package com.stayawake.service;

import java.time.Instant;

public record ProcessInfo(long pid, String name, String commandPath, Instant startTime) {
}
package net.almson.fuse;

import lombok.RequiredArgsConstructor;

/**
 *
 * @author alex
 */
@RequiredArgsConstructor
public class FuseFSError extends Exception {
    final int error;
}

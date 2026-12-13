package com.flameforge.essentialcraft5.shim.attachment;

import java.util.function.Supplier;

public interface IAttachmentHolder {
    default <T> T getData(Supplier<AttachmentType<T>> type) {
        return ((AttachmentStore.Access) this).ec5$attachments().get(type.get());
    }
}

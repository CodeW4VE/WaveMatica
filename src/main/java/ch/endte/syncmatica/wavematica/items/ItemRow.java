package ch.endte.syncmatica.wavematica.items;

import javax.annotation.Nullable;

/** One line of the list: the column titles (no entry), a container (no diff) or one of its wrong slots. */
public record ItemRow(@Nullable ItemVerifier.Entry entry, @Nullable ItemVerifier.SlotDiff diff)
{
    static final ItemRow TITLES = new ItemRow(null, null);
}

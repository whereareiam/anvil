package me.whereareiam.anvil.integration.intellij.scenario.console;

import com.intellij.execution.process.AnsiEscapeDecoder;
import com.intellij.execution.process.ProcessOutputTypes;
import com.intellij.openapi.util.Key;
import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.integration.intellij.scenario.console.model.ConsoleChunk;
import me.whereareiam.anvil.integration.intellij.scenario.console.model.ConsoleOutput;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Decodes source formatting once and retains a bounded styled tail for one console view. Output readers
 * share serialized decoder state. Retained colors do not depend on escape sequences that have already left
 * the history window.
 */
final class ConsoleBuffer {
	private static final int MAX_ENTRIES = 10_000;
	private static final int MAX_CHARACTERS = 2_000_000;
	private static final int MAX_ENTRY_CHARACTERS = 65_536;
	private static final String ENTRY_TRUNCATED = "\n[Output entry truncated.]\n";

	private final ArrayDeque<Entry> entries = new ArrayDeque<>();
	private final Map<Channel, DecoderState> decoders = new HashMap<>();
	private final Set<Channel> observedChannels = new HashSet<>();
	private final Map<String, Channel> latestChannels = new HashMap<>();
	private int characters;
	private boolean truncated;

	/**
	 * Decodes and retains one output entry.
	 *
	 * @return the styled chunks to print and the entry's level
	 */
	@NotNull
	synchronized ConsoleOutput append(
			@Nullable String process,
			@Nullable UUID executionId,
			long sequence,
			@NotNull String text,
			boolean error
	) {
		Entry entry = decodeEntry(process, executionId, sequence, text, error);
		entries.addLast(entry);
		entry.state.retainedEntries++;
		characters += entry.characters;
		while (entries.size() > MAX_ENTRIES || characters > MAX_CHARACTERS) {
			Entry removed = entries.removeFirst();
			characters -= removed.characters;
			removed.state.retainedEntries--;
			prune(removed.state);
			truncated = true;
		}

		return ConsoleOutput.builder().chunks(entry.chunks).level(entry.level).build();
	}

	private Entry decodeEntry(
			@Nullable String process,
			@Nullable UUID executionId,
			long sequence,
			@NotNull String text,
			boolean error
	) {
		DecoderState state = decoder(new Channel(process, executionId));
		state.advanceTo(sequence);

		Key<?> stream = error ? ProcessOutputTypes.STDERR : ProcessOutputTypes.STDOUT;
		String retained = text.substring(0, Math.min(text.length(), MAX_ENTRY_CHARACTERS));
		String prefix = process == null ? "" : "[" + process + "] ";
		List<ConsoleChunk> chunks = new ArrayList<>();
		state.decode(retained, stream, (value, attributes) -> {
			if (!value.isEmpty()) addChunk(chunks, prefix, stream, new ConsoleChunk(value, attributes));
		});

		int retainedCharacters = prefix.length() + retained.length();
		if (retained.length() < text.length()) {
			state.discard(text.substring(retained.length()), stream);
			addChunk(chunks, prefix, stream, new ConsoleChunk(ENTRY_TRUNCATED, ProcessOutputTypes.SYSTEM));
			retainedCharacters += ENTRY_TRUNCATED.length();
		}

		state.level = ConsoleLevel.of(retained, state.level, error);

		return new Entry(state, List.copyOf(chunks), retainedCharacters, state.level);
	}

	private static void addChunk(
			@NotNull List<ConsoleChunk> chunks,
			@NotNull String prefix,
			@NotNull Key<?> stream,
			@NotNull ConsoleChunk chunk
	) {
		if (chunks.isEmpty() && !prefix.isEmpty()) chunks.add(new ConsoleChunk(prefix, stream));

		chunks.add(chunk);
	}

	/**
	 * Replays retained entries of one process, or of all processes when it is null, at or above a level.
	 */
	synchronized void replay(@Nullable String process, @NotNull ConsoleLevel minimum, @NotNull Consumer<ConsoleChunk> output) {
		if (truncated) {
			output.accept(new ConsoleChunk(
					"Earlier output is no longer retained.\n", ProcessOutputTypes.SYSTEM)
			);
		}

		for (Entry entry : entries) {
			if (!entry.level.shownAt(minimum)) continue;
			if (process == null
					|| entry.state.channel.process == null
					|| process.equals(entry.state.channel.process))
				entry.chunks.forEach(output);
		}
	}

	synchronized void discardHistory() {
		entries.clear();
		decoders.values().forEach(state -> state.retainedEntries = 0);
		characters = 0;
		truncated = false;
	}

	synchronized void clear() {
		discardHistory();
		decoders.clear();
		latestChannels.clear();
		observedChannels.clear();
	}

	private DecoderState decoder(Channel channel) {
		Channel latest = latestChannels.get(channel.process);
		if (observedChannels.add(channel)) {
			latestChannels.put(channel.process, channel);
			if (latest != null) {
				DecoderState retired = decoders.get(latest);
				if (retired != null) prune(retired);
			}
		}

		return decoders.computeIfAbsent(channel, DecoderState::new);
	}

	private void prune(DecoderState state) {
		if (state.retainedEntries == 0
				&& !state.channel.equals(latestChannels.get(state.channel.process)))
			decoders.remove(state.channel);
	}

	private record Channel(@Nullable String process, @Nullable UUID executionId) {
	}

	private record Entry(DecoderState state, List<ConsoleChunk> chunks, int characters, ConsoleLevel level) {
	}

	@RequiredArgsConstructor
	private static final class DecoderState {
		private final @NotNull Channel channel;
		private AnsiEscapeDecoder decoder = new AnsiEscapeDecoder();
		private long sequence;
		private int retainedEntries;
		private @Nullable ConsoleLevel level;

		/**
		 * Starts over when output is missing in between: its escape sequences are lost with it.
		 */
		private void advanceTo(long next) {
			if (next <= 0) return;
			if (sequence > 0 && next > sequence + 1) decoder = new AnsiEscapeDecoder();

			sequence = Math.max(sequence, next);
		}

		private void decode(
				@NotNull String text,
				@NotNull Key<?> stream,
				@NotNull AnsiEscapeDecoder.ColoredTextAcceptor output
		) {
			decoder.escapeText(text, stream, output);
			// The native lexer releases consumed input on the next append. Empty input preserves SGR and
			// incomplete escape state.
			decoder.escapeText("", stream, (value, attributes) -> {});
		}

		/**
		 * Leaves out the end of an oversized entry, but follows the styles it sets.
		 */
		private void discard(@NotNull String text, @NotNull Key<?> stream) {
			for (int offset = 0; offset < text.length(); offset += MAX_ENTRY_CHARACTERS)
				decode(text.substring(offset, Math.min(text.length(), offset + MAX_ENTRY_CHARACTERS)), stream,
						(value, attributes) -> {});
		}
	}
}

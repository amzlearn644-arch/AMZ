-- Store compact, real voice-recording waveform samples with each voice message.
-- Values are 5-bit amplitudes (0..31); old messages remain NULL.
ALTER TABLE public.messages
    ADD COLUMN IF NOT EXISTS audio_waveform smallint[];

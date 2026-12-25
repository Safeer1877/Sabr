package app.sabr.journey

import android.content.Context
import app.sabr.core.feed.HadithTaste
import app.sabr.core.journey.Journey
import app.sabr.core.practice.Practice
import java.util.concurrent.Executor

/** The private diary. Nobody but the user ever sees it, and it can be erased for good. */
class JourneyStore(context: Context, writer: Executor, onFailed: (Throwable) -> Unit) :
    SecretFile<Journey>(context, "journey", SecretFormat(Journey(), Journey::encode, Journey::decode), writer, onFailed)

/** What the feed of hadiths has learned. It says much about someone, so nobody else can read it. */
class TasteStore(context: Context, writer: Executor, onFailed: (Throwable) -> Unit) :
    SecretFile<HadithTaste>(
        context,
        "taste",
        SecretFormat(HadithTaste(), HadithTaste::encode, HadithTaste::decode),
        writer,
        onFailed,
    )

/** Dhikr, reading and the days the user came by. Worship is private too, so it is kept in the same way. */
class PracticeStore(context: Context, writer: Executor, onFailed: (Throwable) -> Unit) :
    SecretFile<Practice>(
        context,
        "practice",
        SecretFormat(Practice(), Practice::encode, Practice::decode),
        writer,
        onFailed,
    )

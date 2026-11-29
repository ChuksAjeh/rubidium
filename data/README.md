# data

Downloaded market data for `loadgen`'s `LobsterReplaySource`. Nothing
in this folder except this README is committed: `.gitignore` ignores
everything else here.

## Do not commit the data

LOBSTER's files are LOBSTER's, not this project's, and come with their
own terms of use. Read the terms and conditions linked from the LOBSTER
site before using them. Keep the files local, and do not add them to
Git, a release or a container image.

## Getting the LOBSTER sample

1. Open the sample page: <https://php.lobsterdata.com/info/DataSamples.php>
   (checked 29 November 2026; the newer `lobsterdata.com` site does not
   link to it).
2. Download one sample. Each covers one Nasdaq trading day, 21 June
   2012, for one of AMZN, AAPL, GOOG, INTC or MSFT, at 1, 5 or 10
   levels. GOOG at level 1 is the smallest, at about 0.5 MB.
3. Unzip it into this folder, for example `data/lobster/GOOG/`.

Each sample contains a `message` file, an `orderbook` file (both CSV)
and a readme.

## What is in the files

From LOBSTER's output description
(<https://php.lobsterdata.com/info/DataStructure.php>):

- **Message file**, one row per event: time (seconds after midnight),
  event type, order ID, size, price, direction.
  - Event types: 1 new limit order, 2 partial cancel, 3 full delete,
    4 visible execution, 5 hidden execution, 6 cross trade (for
    example an auction), 7 trading halt.
  - Price is the dollar price times 10,000, the same scale as
    `model`'s `Price`.
  - Direction: 1 buy, -1 sell.
- **Order book file**: row k is the book after message k, as ask price,
  ask size, bid price, bid size for each level. Empty levels hold dummy
  prices and a size of 0.

How the replay seeds the venue, and why executions are not replayed
as orders, are Step 8 questions in the plan.

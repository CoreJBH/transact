<p align="center">
  <img src="docs/icon.png" width="118" alt="TransAct">
</p>

<h1 align="center">TransAct</h1>

<p align="center"><b>Swap bitcoin for USDT — or USDT for bitcoin — with both sides locked before anything moves.</b></p>

<p align="center">
  <img alt="dependencies 0" src="https://img.shields.io/badge/dependencies-0-0f9d6e">
  <img alt="single file build" src="https://img.shields.io/badge/build-single%20file%20HTML-0f9d6e">
  <img alt="solc 0.8.26" src="https://img.shields.io/badge/contract-solc%200.8.26-0f9d6e">
  <img alt="tests passing" src="https://img.shields.io/badge/tests-638%20passing-0f9d6e">
  <img alt="arbitrum" src="https://img.shields.io/badge/chain-Arbitrum%20Sepolia%20%2F%20One-0f9d6e">
  <img alt="android 0.7.3" src="https://img.shields.io/badge/android-0.7.3-0f9d6e">
  <img alt="english only" src="https://img.shields.io/badge/UI-English%20only-0f9d6e">
</p>

<p align="center">
  <img src="docs/preview.png" alt="TransAct on a phone: ready, both sides locked, completed" width="100%">
</p>

TransAct is a non-custodial **Lightning bitcoin ⇄ USDT atomic swap**: one HTML file, no framework,
no wallet vendor, no custodian. Three steps — **1 the Lightning invoice, 2 the USDT address,
3 Approve** — and underneath them a single SHA-256 hashlock that settles both legs with the same
32-byte secret.

## How the swap settles

One secret `R` and its hash `H = SHA-256(R)` bind both legs to the same terms.

* **The USDT side picks `R`.** It states `H` as the payment hash of its Lightning invoice and locks
  the USDT with `CleanSwapHTLC.lock(H, timelock, receiver, token, amount)` on Arbitrum. The escrow
  has no owner, no fee and no upgrade path, and its only ways to move the tokens are `claim` and,
  after the timelock, `refund`.
* **The bitcoin side pays that invoice.** A Lightning HTLC is settled by revealing its preimage, so
  the payer learns `R` at the moment the payment becomes irrevocable — and not before.
* **The same `R` opens the escrow.** `claim(swapId, R)` checks `sha256(R) == H` and pays the receiver
  from the escrow. The secret is the only key to the tokens, and the only way to learn it is to have
  paid the bitcoin leg.
* **The bitcoin leg ends first.** If the USDT is never claimed, `refund` returns it to the funder
  after the timelock; if the bitcoin payment never settles, its own CLTV expiry returns it to the
  payer. The USDT side knows `R` from the start, so it can collect the sats at any moment until the
  Lightning payment expires. The escrow therefore has to stay open for longer than that: a payment is
  refused unless it is over at least three hours before the escrow closes. The other way round, the
  USDT side could wait for the refund and then collect the sats as well.
* **How long that is.** The app counts the invoice's final delta, its route hints and 144 blocks for
  the hops the payer's wallet picks, at twelve and a half minutes a block. A new swap asks for a
  48-hour window, or longer when the invoice needs it (7 days at most). An ordinary payment settles in
  seconds; the window only matters when a side stops answering, and then the USDT stays locked until
  it ends.
* **What the app cannot see.** The wallet picks the route, and some wallets accept routes longer than
  144 blocks. The waiting screen states the most blocks the payment may stay open; a wallet that
  shows the number lets the payer check it.

Settlement rests on SHA-256 and the two chains' own timelocks — no custodian, escrow agent, oracle,
cross-chain bridge or wrapped asset sits in the path. The app holds no key: it builds the calls,
reads the chain and verifies the terms, and the wallet signs.

## Download

| | |
| --- | --- |
| Release | [**TransAct v0.7.3** (versionCode 26)](https://github.com/CoreJBH/transact/releases/tag/v0.7.3) - the latest |
| APK | [`transact-v0.7.3-vc26.apk`](https://github.com/CoreJBH/transact/releases/download/v0.7.3/transact-v0.7.3-vc26.apk) - 230,175 bytes |
| APK SHA-256 | `7bf75d419d3c30a7d426c94c0850ec0baa47ac176d692193ee337f0ffbe8bbf8` |
| Signing certificate SHA-256 | `888a76ed67b3def1ffdf815e5274848bc2f9de9cdf1a8c94b8d8fb29e68d1bc2` |
| Package | `com.corejbh.cleanswap` - installs over 0.7.2 as an update of the same app |
| Android | 7.0 (API 24) or newer |

```bash
curl -LO https://github.com/CoreJBH/transact/releases/download/v0.7.3/transact-v0.7.3-vc26.apk
sha256sum transact-v0.7.3-vc26.apk
# 7bf75d419d3c30a7d426c94c0850ec0baa47ac176d692193ee337f0ffbe8bbf8
apksigner verify --print-certs transact-v0.7.3-vc26.apk
# Signer #1 certificate DN: CN=CleanSwap, O=CoreJBH, C=KR
# Signer #1 certificate SHA-256 digest: 888a76ed67b3def1ffdf815e5274848bc2f9de9cdf1a8c94b8d8fb29e68d1bc2
```

`SHA256SUMS.txt` beside the APK carries the same hash line, and every build is signed with the same
release key (v2 scheme), so an update installs over the previous version instead of standing beside
it. Practice mode needs no escrow, no key and no network beyond the price line, so a first run can
rehearse the whole flow before any real USDT is involved.

## What it does

* **Three steps, in both modes.** `1 Partner's Lightning invoice` (a hold invoice that states its
  payment hash) -> `2 Your USDT address` (the `0x...` that receives the
  USDT on Arbitrum) -> `3 Approve`. Practice and Wallet build the same screen from the same markup;
  a rehearsal cannot teach a different flow than the real thing. The direction flip still reverses
  the steps, `Sample` still exists in Practice and nowhere else.
* **The chain is the referee, and it is asked twice.** The escrow is read with
  `eth_call swaps(swapId)` against Arbitrum's public endpoints (`sepolia-rollup.arbitrum.io/rpc`
  and `arbitrum-sepolia-rpc.publicnode.com` for Sepolia, `arb1.arbitrum.io/rpc` and
  `arbitrum-one-rpc.publicnode.com` for One), with `eth_blockNumber` and `eth_getCode` as the check
  that the endpoint and the contract are really there before anything is approved, and
  `eth_getTransactionReceipt` for a transaction a wallet sent. With two or more endpoints, a state
  that money depends on is believed only when two of them answer the same thing.
* **The real chain is entered on purpose.** The page opens on Arbitrum Sepolia. Choosing
  **Arbitrum One** in Setup brings a sheet that states three things - the escrow contract is not
  audited, real funds can be lost, and no escrow is published on that chain yet - and the chain
  changes only after its box is ticked and its button pressed. Cancel, Escape or a tap on the
  dimmed page keeps Sepolia selected and stored. While Arbitrum One is selected, a slim
  `MAINNET — UNAUDITED CONTRACT · REAL FUNDS AT RISK` strip stands on every screen (not a toast),
  and a wallet swap in progress holds its network the way it holds its mode: the escrow its USDT
  was locked in lives on the chain it was started on.
* **The swap id is the terms plus the funding address.** `swapId = sha256(abi.encodePacked(hashlock,
  sender, receiver, token, amount, timelock))`. The side that funds the escrow knows the id from its
  own wallet; the other side gets the address from the funding side's code, or from the lock
  transaction itself (its `Locked` event names the sender, so a smart contract wallet is read as
  the address that funded it). A record found under the id is compared
  field by field - hashlock, sender, receiver, token, amount, timelock - before it is believed.
* **The verdict comes in plain English.** `swaps(id)` returns the whole record; the app compares it
  against the terms on screen (hashlock, receiver, token, amount, timelock) and says one of: nothing
  locked yet / holds your X USDT until the swap closes or the window ends / paid out / sent back /
  not the agreed swap. A record that disagrees with the terms on screen is refused, not guessed
  about.
* **Nothing completes on a tap - in either mode.** In Wallet mode `Approve` is refused outright
  while the USDT is not in the escrow; once the chain says `locked`, the screen waits for the
  bitcoin payment; `I paid` starts a watch on the escrow (12 s poll) and **nothing** - not
  `I paid`, not `Check chain`, not a reload - closes the swap before the contract says `claimed`.
  A refunded record closes it as refunded, and the receipt says so. Practice runs the same
  sequence: `Approve` -> **Waiting for payment** -> `I paid` -> the same reading -> **Swap
  complete**, against the stand-in escrow, at rehearsal speed (a lock and a claim land a moment
  after the tap rather than waiting for a partner).
* **Signing stays in your wallet.** The app holds no key and never asks for one. With a wallet in
  the page (`window.ethereum`, EIP-1193 - an injected browser wallet) the approve/lock/claim/refund
  calls are sent from it, the USDT allowance is checked and an `approve` is requested only when it
  is short. Without one, the exact call (`to`, `data`, `chainId`) is copied as text for another
  wallet app, or opened as an **EIP-681** `ethereum:...` link, and the transaction hash is pasted
  back - the app reads the receipt itself and still judges only what the escrow says.
* **Setup is one panel, used once.** The chain line at the top (Arbitrum Sepolia / Arbitrum One)
  opens it: the escrow contract address, the USDT token address, optional RPC endpoints
  (comma-separated; more than one means a cross-check). With no contract set, the panel offers the
  deploy hand-off: **Copy bytecode** (solc 0.8.26 creation code, embedded in the page) and **Open
  Remix**. The setup survives in `localStorage` under one key, one escrow, token and endpoint list
  for each network, and nothing but this panel ever writes it.
* **Only a signed, priced invoice with a payment hash is accepted.** A BOLT11 hold invoice
  (`lnbc...`) that carries the standard `payment_hash` field and a signature the page verifies; its
  amount has to be stated. A BOLT12 invoice (`lni1...`) is decoded and refused, because
  its Schnorr signature is not one this page verifies; a BOLT12 offer (`lno1...`) is
  refused with a sentence and an explanation, because the invoice it produces gets a hash of its own
  (see below).
* **The terms leave as a code, not as a web address.** `Share code` copies `cleanswap:...`
  (base64url JSON: both amounts, the window, the hashlock, the USDT address, and in Wallet mode the
  chain, the escrow and the address that funds it - still under the 340-byte QR budget, because the
  hashes and addresses inside are packed as bytes). No host, no path, no name, nothing taken from
  `location.href`.
* **`<- Back` from a running or finished swap** returns to the filled-in form; a swap nobody paid
  is not quietly settled by leaving it.

## The three steps

| Step | On screen | What is checked before `Approve` moves |
| --- | --- | --- |
| 1 | the Lightning invoice - `Open in wallet`, `Copy`, `QR` in both modes, `Sample` in Practice only | bech32 checksum, a `payment_hash` present and stated once (an offer is refused: it has none), the payee's signature verified, an amount stated and equal to the swap, not expired, `bc` network, an expiry at least an hour past the escrow window, and - when a code arrived first - a hash equal to the one that code pinned |
| 2 | the USDT address | an Arbitrum `0x` address with exactly 40 hex characters, not the zero address, and a mixed-case one has to match its EIP-55 spelling (all-lower and all-upper pass). In Wallet mode a TRON `T` address is decoded and checked, then refused with the reason: this swap pays on Arbitrum |
| 3 | `Approve` | the two are bound to one `H`, the window is neither too short nor too long, and in Wallet mode the chain is asked before anything else happens: endpoints alive and agreeing, contract deployed, escrow state for `swapId` |

Anything refused is named in plain English and never in jargon, and the hidden log keeps the decoded
fields for a support question.

## Wallet mode - the real escrow

<p align="center">
  <img src="docs/wallet.png" width="360" alt="TransAct wallet mode: invoice, address, approve">
</p>

A swap in Wallet mode runs on the chain, and every step that touches USDT has the contract behind it:

1. **You send bitcoin** (`btc2u`): the *partner* locks the USDT first. `Approve` reads the escrow;
   nothing there (or a record for different terms) stops the swap with a sentence. Once the chain
   says `locked`, the screen becomes **Waiting for payment**: the invoice, `Open in wallet` /
   `Copy` / `QR`, and `I paid` below.
2. **`I paid` starts the watch.** The screen changes to **Paid, waiting for the USDT** and polls the
   escrow every 12 s. When your partner reveals the secret R in a `claim`, the record flips to
   `claimed` and the swap closes - on the chain's word, not yours. `Check chain` reads it sooner;
   `Paste tx` takes a transaction hash instead.
3. **You send USDT** (`u2b`): `Approve` builds the `lock()` call from the terms on screen. With a
   wallet in the page, the allowance is checked first and the approve + lock are sent from it;
   without one, `Copy call` / the `ethereum:` link carry the call to another wallet and `Paste tx`
   brings the hash back. The app reads the receipt, then the record: only `locked` moves the swap
   to waiting, only `claimed` completes it.
4. **The window runs out**: the refund button appears for your side of the escrow, and a record
   that says `refunded` closes the swap as **Swap closed**, with the receipt saying the USDT went
   back.

<p align="center">
  <img src="docs/paying.png" width="360" alt="TransAct in Wallet mode: waiting for the payment, escrow state underneath">
</p>

Completed swaps land as one-line entries under **Recent**, and the receipt names the chain it
settled on (`Arbitrum Sepolia · paid on chain`).

**Practice mode** runs the identical screen, gates and readings against an in-page stand-in for the
escrow: the same `swaps(id)` record shape, the same classifier, the same sentences, the same
**Waiting for payment** / `I paid` / **Paid, waiting for the USDT** screens. The chain line at the
top names Arbitrum Sepolia and the stand-in escrow, so nothing has to be deployed to rehearse. The
receipt says `Practice · simulated`. A rehearsal is never written to Recent.

---

## On-chain architecture (Arbitrum Sepolia / Arbitrum One)

```
   bitcoin leg (Lightning)                    USDT leg (Arbitrum)
   -------------------------                  -------------------------
   invoice, payment_hash H          <------>  CleanSwapHTLC.lock(H, T2, receiver, token, amount)
   paid by the BTC payer                      swapId = sha256(H ‖ sender ‖ receiver ‖ token ‖ amount ‖ T2)
            |                                          |
            |  the same 32-byte secret R               |  claimed: swapId, R
            v                                          v
   whoever holds R settles both         CleanSwapHTLC.claim(swapId, R): sha256(R)==H,
   (reveal R in the claim)              USDT transferFrom escrow to receiver, Claimed(R)

   timeout path:            CleanSwapHTLC.refund(swapId) after T2 - tokens back to the sender
   app's view of it all:    eth_call swaps(swapId) - 8 words: hashlock, amount, timelock,
                            token, sender, receiver, claimed, refunded
```

* **The swap id is computed off the terms and the funding address.** Both phones compute
  `sha256(abi.encodePacked(hashlock, sender, receiver, token, amount, timelock))`. The funding side
  knows `sender` from its wallet and puts it in its code; the other side learns it from that code or
  from the lock transaction. The `sender` is what stops a third party from locking the same terms
  first and refunding them later: with a different sender they get a different id, and the real lock
  is unaffected.
* **Arbitrum parameters.** Sepolia test chain id `421614` (`0x66eee`), One mainnet chain id
  `42161` (`0xa4b1`). Both are offered in Setup, Sepolia by default; the mainnet token is the
  6-decimal USDT at `0xFd086bC7CD5C481DCC9C85ebE478A1C0b69FCbb9` (the app also reads `decimals()`
  semantics at 6 and shows the USDT amount the way a wallet does).
* **Public endpoints, cross-checked.** Sepolia: `sepolia-rollup.arbitrum.io/rpc` and
  `arbitrum-sepolia-rpc.publicnode.com`. One: `arb1.arbitrum.io/rpc` and
  `arbitrum-one-rpc.publicnode.com`. Endpoints typed in Setup replace them all - a person who runs
  their own node did not ask for a public one to be asked instead, and one endpoint is its own
  answer. With more than one, `swaps(id)`, `eth_blockNumber` and `eth_getCode` are asked of all of
  them and believed only when two agree; otherwise the screen says the endpoints disagree and
  nothing is approved. A failed request walks to the next endpoint for the calls that are not part
  of that cross-check.
* **No key ever enters the app.** EIP-1193 injection (`window.ethereum`) sends what the page cannot
  sign; everything else is a copy/link/paste hand-off. The app reads, computes and judges; the
  wallet signs.
* **`contracts/CleanSwapHTLC.sol`** - `^0.8.26`, custom errors, packed struct, one slot of
  booleans, checks-effects-interactions, no owner, no fees, no proxy. `lock` pulls the token via a
  checked `transferFrom`, `claim` reveals R and pays the receiver, `refund` returns to the sender
  after `timelock`; `swaps(swapId)` is the public getter the app reads; `computeSwapId(...)` mirrors
  the app's own packed SHA-256. Token movement goes through `_safeTransfer`/`_safeTransferFrom`:
  a token that returns no bool is accepted, and any transfer whose actual balance movement is not
  the agreed amount reverts (`TransferAmountMismatch`). Events: `Locked`, `Claimed` (with R in the
  clear), `Refunded`. `contracts/TestUSDT.sol` is a throwaway 6-decimal ERC-20 with `faucet()` for
  Sepolia, beside `FeeUSDT` (1% on every transfer) and `QuietUSDT` (returns no bool) for the tests.
* **Timelock bounds are the safety margin**: the contract refuses a timelock closer than
  `MIN_TIMELOCK_DELTA` (30 minutes) and one further than `MAX_TIMELOCK_DELTA` (7 days), so the
  funding side's money cannot be parked for a season. The app applies the same floor and ceiling, and
  on top of them refuses a window that a payment of the invoice could outlast (see *How the swap
  settles*), which for an ordinary invoice means about 37 hours.

### Lightning side: a payment hash or nothing

One reader parses everything - `lno1…` (BOLT12 offer), `lni1…` (BOLT12 invoice), `lnbc…`/`lntb…`
(BOLT11), with or without the `lightning:` prefix - and the swap gate accepts only a string that
states its own payment hash.

* **BOLT11 encode** (`lnbc…`) — hold invoices: bech32 checksum, 35-bit timestamp, `p`/`d`/`x`
  tagged fields, a 65-byte signature slot, `payment_hash = H`, and an expiry.
* **BOLT12 invoices** (`lni1…`) are decoded - `invoice_payment_hash` (TLV 168), amount (170),
  creation time (164), expiry (166) - and then **refused**: their Schnorr signature is not one this
  page verifies, so the refusal asks for an ordinary Lightning invoice, which is. The app's own
  type-80 tag is reported separately and is never mistaken for the payment hash. An invoice with no
  creation time or no expiry is refused at the decoder rather than read as one that never ends.
* **BOLT12 offers** (`lno1…`) are recognised and **refused**. An offer cannot carry a payment hash,
  and the invoice a wallet gets for it is built by the payee's node with a fresh random hash, so
  hashing the offer's own bytes would lock the USDT to a hash no Lightning payment ever moves. The
  refusal says what to ask for instead: a hold invoice made for this swap.
* Wallet hand-off: `lightning:<invoice>` deep link, one-tap copy, and a locally generated QR
  (own encoder, byte mode, EC level M — falling back to L for long requests — versions 1–13).

> Honest limit: invoices the app mints carry deterministic filler signatures; they parse, checksum
> and hash correctly, but no node will route them. They exist to exercise the gate and the screen.

### What the screen deliberately hides

The verification did not get weaker, it moved out of sight. The hidden event log (`#log`) records
every decoded field, hash comparison and refusal for a support question. Addresses, hashes and
selectors appear only where the person swapping needs none of them: the Setup panel (deploy), the
copied call (wallet hand-off) and the log.

---

## Repository layout

```
ln-usdt-swap.html            built single-file app (also dist/cleanswap.html)
build.py                     src/ -> single file (+ the APK asset); refuses to emit Hangul;
                             compiles the escrow and embeds its creation bytecode
src/
  index.template.html        screen markup: two cards, three steps, one Approve bar, the setup panel
  app.css                    dark forest theme (obsidian green, mint accents), fixed action bar, mobile-first
  app.js                     the header and the wrapper: the modules below are spliced in here
  modules/
    core.js                  constants, the state object, hashing (sha256, keccak, secp256k1 helpers),
                             formatting, the on-screen log
    storage.js               the setup per network, and the swap record a killed page picks up again
    chain.js                 the swap id, endpoints, the quorum, the chain clock, escrow ABI and reads
    wallet.js                an EIP-1193 wallet, the calls it sends, claim, refund, a pasted receipt
    crypto.js                secp256k1, bech32, the BOLT11 / BOLT12 codecs
    swap.js                  escrow calldata, the swap code, the inputs it is read from
    gate.js                  the one gate a tap has to pass
    render.js                the three-step screen and the gate under it
    actions.js               what a tap does, the rehearsal escrow, codes arriving, the QR
    price.js                 the BTC/USD quote, cross-checked between two public APIs
    ui.js                    the setup panel, the event wiring and the ACT table
    boot.js                  wiring the page and starting it
    bridge-prod.js           the shipped window handle: acceptCode, and nothing else
    bridge-test.js           the test build's handle (build.py --test; never in a shipped page)
  qr.js                      dependency-free QR encoder (byte mode, 1-13, L/M/Q/H)
contracts/
  CleanSwapHTLC.sol          sha256 hashlock, ERC-20 escrow, timelock refund, swaps(id) getter
  CleanSwapHTLC.bin          creation bytecode, checked against the source by the build and the tests
  TestUSDT.sol               6-decimal faucet token, plus FeeUSDT, QuietUSDT and ReentrantUSDT for the escrow tests
docs/                        icon and screens, and the WalletConnect / NWC design for the next
                             milestone (walletconnect-nwc.md)
tools/                       invoice minting, icons, QR and doc-shot helpers
test/
  headless.js                Playwright end-to-end suite, with a mock JSON-RPC endpoint on 127.0.0.1
  contract-evm.py            contract behaviour on py-evm + the page's ABI against eth_abi
  qr-crosscheck.py           QR matrices vs python-qrcode (64 fixed-mask matrices)
  invoice-crosscheck.py      minted invoices vs an independent BOLT11 decoder + secp256k1/OpenSSL
  android-shell.py           the shell's own promises: FLAG_SECURE, no cache, no instance state,
                             one https document, mixed content off, release signing fail-closed
  verify-english.py          Hangul must be 0 in every text file, path and commit
  run-all.sh                 everything above with the right env
android/                     WebView wrapper (com.corejbh.cleanswap, v0.7.3, versionCode 26)
```

## Build

```bash
python3 build.py           # -> ../ln-usdt-swap.html, dist/cleanswap.html and the APK asset
python3 build.py --test    # -> build/cleanswap.test.html, the same page with the test handle
```

The app is built from `src/modules/` in the order listed in `build.py`, spliced into `src/app.js`
and inlined into one self-contained file. solc 0.8.26 (`.tools/solc-*` or `$SOLC`) compiles the
escrow; its creation bytecode is embedded in the page for the Setup panel's deploy hand-off, and
`contracts/CleanSwapHTLC.bin` is checked against the same source. Network use: the two BTC/USD
quotes (`mempool.space` and Coinbase), and the Arbitrum JSON-RPC reads of the escrow. The build
fails if any source file contains a Hangul character, and the production build refuses to emit a
page with the test handle in it. The test build is the only artifact that carries
`window.CLEANSWAP`'s state and actions; it is not in `dist/` and not staged into the APK.

## Verification & test results

All suites pass on this tree:

| Suite | What it covers | Result |
| --- | --- | --- |
| `test/headless.js` — Playwright against a mock Arbitrum JSON-RPC endpoint | the three steps in both modes, the direction flip, every refused invoice, address and window, the `cleanswap:` code round trip, the wallet hand-off, the on-chain verdicts, the cross-checked price, the mainnet sheet and its standing banner, and the CSP | **638/638** |
| `test/contract-evm.py` — solc 0.8.26 and py-evm, plus `eth_abi` | the escrow's real bytecode: `lock`, `claim`, `refund`, the timelock bounds, fee and no-bool tokens, a re-entering token, and the exact calldata the page builds | **58/58** |
| `test/invoice-crosscheck.py` — an independent BOLT11 decoder and OpenSSL | every invoice the app mints: bech32, signature recovery, amount, expiry, and BOLT #11's own vectors | **79/79** |
| `test/qr-crosscheck.py` — `python-qrcode` | every module of every mask across eight payloads | **64/64** |
| `test/android-shell.py` — the shell's source | `FLAG_SECURE`, no cache and no saved state, one document over https, the https allowlist, cleartext off, the release signing gate, and the APK workflow | **46/46** |
| `test/verify-english.py` | Hangul count across every tracked file, path and commit message | **0 characters** |

```bash
bash test/run-all.sh      # build + English + headless + shell + EVM + QR + invoices
```

Screenshots of the form, the wallet flow (waiting, paid, settled, refunded), the setup panel, the
blocked form, the lock hand-off and the code QR are written to `shots/v5*-*.png` by the headless
suite.

## Deploying the escrow (once per network)

1. Wallet mode -> the chain line -> **Setup**.
2. Pick the network. **Arbitrum One** asks first: the sheet states that the contract is unaudited,
   that real funds can be lost and that no escrow is published there yet, and the chain changes
   only with the box ticked and the button pressed. From then on the warning strip stands on every
   screen until Sepolia is chosen again. **Copy bytecode**, open **Remix**, paste it as one file
   with the `// SPDX` line removed (or paste `contracts/CleanSwapHTLC.sol` from this repository and
   compile with solc 0.8.26), deploy with your wallet - Sepolia for a rehearsal.
3. Copy the deployed address, and the token address (deploy `TestUSDT.sol` on Sepolia and tap its
   `faucet()`; on One it is USDT's own contract), into Setup and **Save**.
4. `Check` reads the chain and tells you the escrow reads like the swap contract. Everything else
   stays on the phone; the other phone learns the address from a `cleanswap:` code.

Each network keeps its own escrow, token and endpoint list: switching the network in Setup shows
that network's set, and nothing typed for one is read while the other is selected. A wallet swap in
progress keeps its network: the network buttons are dimmed and a tap says the switch waits until
the swap is finished or left behind.

## Android wrapper

`android/` is a dependency-free `WebView` shell (package `com.corejbh.cleanswap`, `versionName
0.7.3`, `versionCode 26`). The launch screen is drawn in the shell as well: `SplashView` paints the
arrows on their tile under a mint glow, the `TRANSACT` wordmark and the app's one line, fades in and
out over about a second, and is then removed from the frame - the WebView loads underneath it the
whole time, so no swap waits for it. On Android 12 and later the theme hands the system splash the
same dark field and the same arrows, so there is no white frame before the app's own screen.

The shell owns the hand-offs the WebView cannot: `lightning:`, `bitcoin:`
and `ethereum:` links (the EIP-681 call) become an `ACTION_VIEW` intent, so **Open in wallet**
and the escrow call open the installed wallet instead of failing with
`net::ERR_UNKNOWN_URL_SCHEME`; a phone with no such app gets a toast rather than a crash, and the
manifest declares a `<queries>` entry for all three schemes so Android 11+ package visibility does
not hide them. The scheme list is an allowlist - `lightning:`, `bitcoin:`, `ethereum:` and `https:`
and nothing else - so a link the page never needs cannot reach an app on the phone. The page is
served to the WebView from the app's own virtual origin (`https://appassets.androidplatform.net`,
answered by the shell from `assets/index.html`), not from `file://`, so file access and universal
file access are both off while the chain reads and the quote work as ordinary CORS requests, and
`data:`/`blob:` documents are not treated as the app's own page. Safe Browsing stays on. `cleanswap:`
intents are quoted with `JSONObject.quote`, and a code handed over by another app opens TransAct on
it. A release build is minified and shrunk by R8 with `proguard-rules.pro` keeping the shell's entry
points.

GitHub Actions builds `cleanswap.apk` on every push to `main` and on `v*` tags, and what it builds
is the **signed release** - never a debug APK. The workflow this repository maintains is
`android/ci/apk-release.yml`: it assembles `release`, writes the keystore from
`CLEANSWAP_KEYSTORE_BASE64` and stops before any APK exists when the secret or a password is
missing, collects the APK from `outputs/apk/release`, checks its certificate with `apksigner`, and
uploads it as a workflow artifact. Every action it runs is pinned to a full commit SHA, with the
release that SHA came from written beside it, so a moved tag cannot change what a run executes.

GitHub reads `.github/workflows/apk.yml`, and the app's automation has no `workflows` permission -
a push that touches that path is refused by GitHub. So the file under `.github/workflows/` has to be
replaced by hand with `android/ci/apk-release.yml` (the two are otherwise identical, and the shell
test says out loud when they differ). Until that paste happens, the workflow GitHub runs is whatever
that file last said; after it, every push builds the signed release.

### Signing a release

A release APK is signed with a long-lived key: a debug signature would install, but it could never
update an installed release, and each CI runner would make a different one. The four values come
from the environment, or from `android/keystore.properties` (git-ignored) for a local build:

```properties
CLEANSWAP_KEYSTORE=keystore/cleanswap-release.jks
CLEANSWAP_KEYSTORE_PASSWORD=…
CLEANSWAP_KEY_ALIAS=cleanswap
CLEANSWAP_KEY_PASSWORD=…
```

```bash
cd android
export CLEANSWAP_KEYSTORE_PASSWORD=… CLEANSWAP_KEY_ALIAS=cleanswap CLEANSWAP_KEY_PASSWORD=…
CLEANSWAP_KEYSTORE=keystore/cleanswap-release.jks gradle assembleRelease
```

When any of the four is missing, `assembleRelease`, `bundleRelease` and `installRelease` stop before
any APK exists and say which one is missing - a build signed with a debug key would install once and
never update. `assembleDebug`, lint and the tests need no key. In CI the key is
`CLEANSWAP_KEYSTORE_BASE64` (base64 of the .jks) plus the three passwords as repository secrets;
`android/ci/apk-release.yml` writes it to a temporary file, assembles the release, and checks the
certificate with `apksigner` before uploading. The four secrets and the workflow file are both
needed: secrets alone leave a run with no keystore, and the file alone leaves a run that builds
nothing.

## Security notes and limitations

* This is a **prototype**. The contract is minimal by design and **has not been audited**; do not
  escrow real value with it. On Arbitrum One, real USDT is real money.
* The mainnet guard shipped in 0.7.3 is the **first stage** and says no more than it is: it asks
  before the chain changes, states the three risks on that sheet, keeps a standing warning on every
  screen while Arbitrum One is selected, and holds a running swap's network. It does not make the
  contract audited, and it does not publish an escrow on Arbitrum One - `CHAINS.mainnet.escrows` is
  still empty, so a swap there still needs an escrow deployed and pointed at in Setup. A consent is
  remembered as the chain choice itself, so a phone that already chose Arbitrum One opens on it with
  the warning up rather than asking on every launch.
* The app reads the chain and builds calls; it never signs. Anything it says is settled on-chain is
  read from the contract, and everything else it says is a sentence, not a receipt.
* The read path is the page's own JSON-RPC client against public endpoints (or the ones you set).
  With two or more endpoints the state is read by quorum, so one lying node is caught by the
  disagreement, and so are receipts and transactions. With a single endpoint that node is trusted by
  definition: a line under the chain row says one node answers and nothing is cross-checked, so the
  screen never claims a check that did not happen. Run your own node for real value.
* The escrow guards `lock`, `claim` and `refund` against re-entry, and refuses a zero hashlock or a
  receiver that is the escrow itself. It is still not audited.
* The page runs under its own Content-Security-Policy: the inline script and style are allowed by
  SHA-256 hash (no `'unsafe-inline'`), no frame or script from another origin, `data:` images only,
  and connections only to the chain endpoints. A code, an invoice or a lock code is a stranger's
  text and is parsed as data - never as markup (the QR is drawn with `createElementNS`, its caption
  set as text).
* A `cleanswap:` code carries terms only. It is not a web address, has no host, and is never built
  from the page's own URL - and it never changes the setup: the chain and the escrow in a code are
  requirements that must already match, not settings that get written.
* A running swap in Wallet mode is put away in one `localStorage` key (`cleanswap.swap.v1`) so a
  page Android killed while a wallet was in front comes back to it: the terms, the window, the
  amount, the addresses and the transaction hashes - **and never the payment secret**, which is not
  part of the terms. Settling, a refund, `Back` and a reset remove the record; one for another
  network or another escrow is not acted on, and one is dropped after 30 days. Setup is the other
  key, with one escrow, token and endpoint list per network. A practice swap is never written. The
  Android shell still keeps nothing of a swap in the instance state.
* A BOLT11 invoice's signature is checked, but a BOLT11 invoice names no payee unless it carries an
  `n` tag: without one, the key is recovered from the signature, which proves the invoice was not
  edited, not who made it. The `n` tag, when present, is verified against and must be low-S.
* A BOLT12 invoice (`lni1`) is **not** accepted: its signature is a Schnorr signature over a merkle
  root of its TLVs, and this page has no verifier for it, so it refuses one rather than take terms
  on trust. The refusal asks for an ordinary Lightning invoice.
* Practice invoices are signed with a key that ships in the page: they are real BOLT11 strings and
  they verify, but no node holds that key and no one can pay them. They are rehearsal material, and
  the screen never asks anyone to pay one outside Practice.
* The UI, code, tests and commit messages are English only, and `test/verify-english.py` enforces it.

## Contributors

- [@JBITmstr](https://github.com/JBITmstr)
- Gilbert ([Pickle](https://pickle.com))

## License

MIT for the code in this repository. The TransAct name and icon belong to the project owner.

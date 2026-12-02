// Tests for ../firestore.rules, run against the local Firestore emulator.
// Each case is derived from the rules file and the Kotlin models named in it
// (model/StoredBook.kt, model/MSession.kt, model/MUser.kt, model/TextLimits.kt).
// See README.md for how to run them.

import { readFileSync } from 'node:fs';
import { after, before, beforeEach, describe, it } from 'node:test';
import {
  assertFails,
  assertSucceeds,
  initializeTestEnvironment,
} from '@firebase/rules-unit-testing';
import {
  Timestamp,
  collection,
  deleteDoc,
  deleteField,
  doc,
  getDoc,
  getDocs,
  query,
  setDoc,
  updateDoc,
  where,
} from 'firebase/firestore';

const PROJECT_ID = 'demo-inkle';
const RULES = readFileSync(new URL('../firestore.rules', import.meta.url), 'utf8');

const ALICE = 'alice';
const BOB = 'bob';
const CAROL = 'carol';

// Helpers

/** Copy of base with overrides applied. An override of undefined removes that field. */
function fields(base, overrides = {}) {
  const out = { ...base, ...overrides };
  for (const key of Object.keys(out)) {
    if (out[key] === undefined) delete out[key];
  }
  return out;
}

const str = (n) => 'a'.repeat(n);
const now = () => Timestamp.fromDate(new Date());

// users/{uid}: field names and limits from model/MUser.kt and TextLimits.kt.
const validUser = (uid = ALICE, overrides = {}) =>
  fields(
    {
      user_id: uid,
      display_name: 'Alice',
      avatar_url: 'avatar_1',
      quote: 'Read more',
      reading_goal: 6,
    },
    overrides,
  );

// books/{id}: the minimal document MBook.toStoredDocument writes for a saved book.
const validBook = (overrides = {}, uid = ALICE) =>
  fields({ user_id: uid, google_book_id: 'vol-1' }, overrides);

// books/{id}: every field StoredBook.fields lists.
const fullBook = (overrides = {}, uid = ALICE) =>
  fields(
    {
      user_id: uid,
      google_book_id: 'vol-1',
      title: 'Dune',
      authors: ['Frank Herbert'],
      page_count: 412,
      current_page: 42,
      notes: 'Slow start',
      rating: 4.5,
      started_reading: now(),
      finished_reading: now(),
      finished_on: '2026',
    },
    overrides,
  );

// sessions/{id}: the fields MSession.toStoredDocument writes, with the required ones set.
const validSession = (overrides = {}, uid = ALICE) =>
  fields(
    { user_id: uid, pages: 20, read_on: '02/12/2026', read_at: now() },
    overrides,
  );

let testEnv;

/** A Firestore client for uid, or an unauthenticated one when uid is null. */
function as(uid) {
  const ctx = uid
    ? testEnv.authenticatedContext(uid)
    : testEnv.unauthenticatedContext();
  return ctx.firestore();
}

before(async () => {
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: { rules: RULES },
  });
});

after(async () => {
  await testEnv.cleanup();
});

beforeEach(async () => {
  await testEnv.clearFirestore();
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await setDoc(doc(db, 'users/alice'), validUser(ALICE));
    await setDoc(doc(db, 'users/bob'), validUser(BOB, { display_name: 'Bob' }));
    await setDoc(doc(db, 'books/alice-book'), validBook({ title: 'Dune' }, ALICE));
    await setDoc(doc(db, 'books/bob-book'), validBook({}, BOB));
    await setDoc(doc(db, 'sessions/alice-session'), validSession({}, ALICE));
    await setDoc(doc(db, 'sessions/bob-session'), validSession({}, BOB));
  });
});

// Shared case runners: each (name, data) pair becomes one test.

function denyCreate(label, path, uid, cases) {
  for (const [name, data] of cases) {
    it(`denies ${label} with ${name}`, async () => {
      await assertFails(setDoc(doc(as(uid), path), data));
    });
  }
}

function allowCreate(label, path, uid, cases) {
  for (const [name, data] of cases) {
    it(`allows ${label} with ${name}`, async () => {
      await assertSucceeds(setDoc(doc(as(uid), path), data));
    });
  }
}

// Unauthenticated

describe('unauthenticated requests', () => {
  it('denies reading a user profile', async () => {
    await assertFails(getDoc(doc(as(null), 'users/alice')));
  });

  it('denies creating a user profile', async () => {
    await assertFails(setDoc(doc(as(null), 'users/carol'), validUser(CAROL)));
  });

  it('denies reading a book by id', async () => {
    await assertFails(getDoc(doc(as(null), 'books/alice-book')));
  });

  it('denies listing books', async () => {
    await assertFails(
      getDocs(query(collection(as(null), 'books'), where('user_id', '==', ALICE))),
    );
  });

  it('denies creating a book', async () => {
    await assertFails(setDoc(doc(as(null), 'books/new'), validBook()));
  });

  it('denies creating a session', async () => {
    await assertFails(setDoc(doc(as(null), 'sessions/new'), validSession()));
  });
});

// users/{uid}

describe('users/{uid}: owner access', () => {
  it('lets the owner create their profile', async () => {
    await assertSucceeds(setDoc(doc(as(CAROL), 'users/carol'), validUser(CAROL)));
  });

  it('lets the owner read their profile', async () => {
    await assertSucceeds(getDoc(doc(as(ALICE), 'users/alice')));
  });

  it('lets the owner update their profile', async () => {
    await assertSucceeds(updateDoc(doc(as(ALICE), 'users/alice'), { quote: 'Updated' }));
  });

  it('lets the owner set and then clear the reward', async () => {
    const ref = doc(as(ALICE), 'users/alice');
    await assertSucceeds(updateDoc(ref, { reward: 'Tea', reward_year: 2026 }));
    await assertSucceeds(
      updateDoc(ref, { reward: deleteField(), reward_year: deleteField() }),
    );
  });

  it('lets the owner delete their profile', async () => {
    await assertSucceeds(deleteDoc(doc(as(ALICE), 'users/alice')));
  });
});

describe('users/{uid}: other users and identity', () => {
  it("denies reading another user's profile", async () => {
    await assertFails(getDoc(doc(as(ALICE), 'users/bob')));
  });

  it("denies updating another user's profile", async () => {
    await assertFails(updateDoc(doc(as(ALICE), 'users/bob'), { quote: 'Hacked' }));
  });

  it("denies deleting another user's profile", async () => {
    await assertFails(deleteDoc(doc(as(ALICE), 'users/bob')));
  });

  it('denies creating a profile under another uid', async () => {
    await assertFails(setDoc(doc(as(ALICE), 'users/carol'), validUser(CAROL)));
  });

  it('denies a profile whose user_id differs from the document id', async () => {
    await assertFails(setDoc(doc(as(CAROL), 'users/carol'), validUser(ALICE)));
  });

  it('denies changing user_id on update', async () => {
    await assertFails(updateDoc(doc(as(ALICE), 'users/alice'), { user_id: BOB }));
  });
});

// Each row is a create by carol, so the failure comes from the document, not the owner check.
describe('users/{uid}: invalid documents', () => {
  const u = (overrides) => validUser(CAROL, overrides);
  denyCreate('user profile', 'users/carol', CAROL, [
    ['an unknown field', u({ email: 'carol@example.com' })],
    ['a missing user_id', u({ user_id: undefined })],
    ['a missing display_name', u({ display_name: undefined })],
    ['a missing avatar_url', u({ avatar_url: undefined })],
    ['a missing quote', u({ quote: undefined })],
    ['a missing reading_goal', u({ reading_goal: undefined })],
    ['an empty display_name', u({ display_name: '' })],
    ['a 17-character display_name', u({ display_name: str(17) })],
    ['a non-string display_name', u({ display_name: 42 })],
    ['an unknown avatar_url', u({ avatar_url: 'avatar_8' })],
    ['a differently cased avatar_url', u({ avatar_url: 'Avatar_1' })],
    ['a 101-character quote', u({ quote: str(101) })],
    ['a null quote', u({ quote: null })],
    ['a reading_goal of 0', u({ reading_goal: 0 })],
    ['a reading_goal of 25', u({ reading_goal: 25 })],
    ['a reading_goal stored as a string', u({ reading_goal: '6' })],
    ['a fractional reading_goal', u({ reading_goal: 6.5 })],
    ['an empty reward', u({ reward: '' })],
    ['a 26-character reward', u({ reward: str(26) })],
    ['a null reward', u({ reward: null })],
    ['a reward_year before 2000', u({ reward: 'Tea', reward_year: 1999 })],
    ['a reward_year after 9999', u({ reward: 'Tea', reward_year: 10000 })],
    ['a reward_year stored as a string', u({ reward: 'Tea', reward_year: '2026' })],
    ['a fractional reward_year', u({ reward: 'Tea', reward_year: 2026.5 })],
  ]);
});

describe('users/{uid}: valid boundary documents', () => {
  const u = (overrides) => validUser(CAROL, overrides);
  allowCreate('user profile', 'users/carol', CAROL, [
    ['a 1-character display_name', u({ display_name: 'A' })],
    ['a 16-character display_name', u({ display_name: str(16) })],
    ['an empty avatar_url', u({ avatar_url: '' })],
    ['a null avatar_url', u({ avatar_url: null })],
    ['avatar_7', u({ avatar_url: 'avatar_7' })],
    ['an empty quote', u({ quote: '' })],
    ['a 100-character quote', u({ quote: str(100) })],
    ['reading_goal 1', u({ reading_goal: 1 })],
    ['reading_goal 24', u({ reading_goal: 24 })],
    ['a 25-character reward', u({ reward: str(25), reward_year: 2026 })],
    ['reward_year 2000', u({ reward: 'Tea', reward_year: 2000 })],
    ['reward_year 9999', u({ reward: 'Tea', reward_year: 9999 })],
  ]);
});

// books/{id}

describe('books: owner access', () => {
  it('lets the owner create a minimal book', async () => {
    await assertSucceeds(setDoc(doc(as(ALICE), 'books/new'), validBook()));
  });

  it('lets the owner create a book with every field', async () => {
    await assertSucceeds(setDoc(doc(as(ALICE), 'books/new'), fullBook()));
  });

  it('lets the owner read their book by id', async () => {
    await assertSucceeds(getDoc(doc(as(ALICE), 'books/alice-book')));
  });

  it('lets the owner list their books with where user_id == uid', async () => {
    await assertSucceeds(
      getDocs(query(collection(as(ALICE), 'books'), where('user_id', '==', ALICE))),
    );
  });

  it('lets the owner update the current page', async () => {
    await assertSucceeds(
      updateDoc(doc(as(ALICE), 'books/alice-book'), { current_page: 50 }),
    );
  });

  it('lets the owner clear an optional field', async () => {
    await assertSucceeds(updateDoc(doc(as(ALICE), 'books/alice-book'), { title: deleteField() }));
  });

  it('lets the owner delete their book', async () => {
    await assertSucceeds(deleteDoc(doc(as(ALICE), 'books/alice-book')));
  });
});

describe('books: other users', () => {
  it("denies creating a book under another user's user_id", async () => {
    await assertFails(setDoc(doc(as(ALICE), 'books/new'), validBook({}, BOB)));
  });

  it("denies reading another user's book by id", async () => {
    await assertFails(getDoc(doc(as(ALICE), 'books/bob-book')));
  });

  it("denies listing another user's books", async () => {
    await assertFails(
      getDocs(query(collection(as(ALICE), 'books'), where('user_id', '==', BOB))),
    );
  });

  it('denies listing books without filtering by user_id', async () => {
    await assertFails(getDocs(collection(as(ALICE), 'books')));
  });

  it("denies updating another user's book", async () => {
    await assertFails(updateDoc(doc(as(ALICE), 'books/bob-book'), { current_page: 5 }));
  });

  it("denies deleting another user's book", async () => {
    await assertFails(deleteDoc(doc(as(ALICE), 'books/bob-book')));
  });

  it('denies moving the owner\'s book to another user', async () => {
    await assertFails(updateDoc(doc(as(ALICE), 'books/alice-book'), { user_id: BOB }));
  });
});

describe('books: invalid documents', () => {
  const b = (overrides) => validBook(overrides);
  denyCreate('book', 'books/new', ALICE, [
    ['a missing user_id', b({ user_id: undefined })],
    ['a missing google_book_id', b({ google_book_id: undefined })],
    ['an unknown field', b({ cover_url: 'https://example.com/c.jpg' })],
    ['an empty google_book_id', b({ google_book_id: '' })],
    ['a 101-character google_book_id', b({ google_book_id: str(101) })],
    ['a manual: id of 101 characters', b({ google_book_id: `manual:${str(94)}` })],
    ['an empty title', b({ title: '' })],
    ['a 501-character title', b({ title: str(501) })],
    ['a null title', b({ title: null })],
    ['an empty authors list', b({ authors: [] })],
    ['11 authors', b({ authors: Array(11).fill('Author') })],
    ['authors as a string', b({ authors: 'Frank Herbert' })],
    ['an empty author name', b({ authors: [''] })],
    ['a 201-character author name', b({ authors: [str(201)] })],
    ['a non-string author', b({ authors: [7] })],
    ['a null authors', b({ authors: null })],
    ['a page_count of 0', b({ page_count: 0 })],
    ['a page_count over 100000', b({ page_count: 100001 })],
    ['a page_count stored as a string', b({ page_count: '412' })],
    ['a fractional page_count', b({ page_count: 412.5 })],
    ['a current_page of 0', b({ current_page: 0 })],
    ['a current_page over 100000', b({ current_page: 100001 })],
    ['an empty notes', b({ notes: '' })],
    ['a 1001-character notes', b({ notes: str(1001) })],
    ['a null notes', b({ notes: null })],
    ['a rating below 1', b({ rating: 0.5 })],
    ['a rating above 5', b({ rating: 5.5 })],
    ['a rating stored as a string', b({ rating: '4' })],
    ['started_reading as a string', b({ started_reading: '2026-01-01' })],
    ['finished_reading as a number', b({ finished_reading: 12345 })],
    ['an empty finished_on', b({ finished_on: '' })],
    ['a 51-character finished_on', b({ finished_on: str(51) })],
  ]);
});

describe('books: valid boundary documents', () => {
  const b = (overrides) => validBook(overrides);
  allowCreate('book', 'books/new', ALICE, [
    ['a 100-character google_book_id', b({ google_book_id: str(100) })],
    // A book added by hand: 'manual:' plus a UUID (43 characters).
    ['a manual: id with a UUID', b({ google_book_id: `manual:${str(36)}` })],
    ['a 500-character title', b({ title: str(500) })],
    ['10 authors', b({ authors: Array(10).fill('Author') })],
    ['a 200-character author name', b({ authors: [str(200)] })],
    ['page_count 1', b({ page_count: 1 })],
    ['page_count 100000', b({ page_count: 100000 })],
    ['current_page 1', b({ current_page: 1 })],
    ['current_page 100000', b({ current_page: 100000 })],
    ['a 1000-character notes', b({ notes: str(1000) })],
    ['rating 1', b({ rating: 1 })],
    ['rating 5', b({ rating: 5 })],
    ['a fractional rating', b({ rating: 4.5 })],
    ['a 50-character finished_on', b({ finished_on: str(50) })],
  ]);
});

// Stored placeholders and unknown fields make the whole document invalid, so updates fail until
// they're removed. This is the case the app's invalidStoredBookFields cleanup exists for.
describe('books: legacy fields block updates until removed', () => {
  it('denies an update while the book has an unknown legacy field', async () => {
    await testEnv.withSecurityRulesDisabled((ctx) =>
      setDoc(doc(ctx.firestore(), 'books/legacy'), validBook({ cover_url: 'x' })),
    );
    await assertFails(updateDoc(doc(as(ALICE), 'books/legacy'), { current_page: 5 }));
    await assertSucceeds(
      updateDoc(doc(as(ALICE), 'books/legacy'), { cover_url: deleteField(), current_page: 5 }),
    );
  });

  it('denies an update while placeholder values remain, and allows it once they are removed', async () => {
    await testEnv.withSecurityRulesDisabled((ctx) =>
      setDoc(
        doc(ctx.firestore(), 'books/placeholder'),
        validBook({ notes: '', rating: 0, page_count: 0 }),
      ),
    );
    const ref = doc(as(ALICE), 'books/placeholder');
    await assertFails(updateDoc(ref, { current_page: 5 }));
    await assertSucceeds(
      updateDoc(ref, {
        notes: deleteField(),
        rating: deleteField(),
        page_count: deleteField(),
        current_page: 5,
      }),
    );
  });
});

// sessions/{id}: create, read, delete only

describe('sessions: owner access', () => {
  it('lets the owner create a minimal session', async () => {
    await assertSucceeds(setDoc(doc(as(ALICE), 'sessions/new'), validSession()));
  });

  it('lets the owner create a session with every field', async () => {
    await assertSucceeds(
      setDoc(
        doc(as(ALICE), 'sessions/new'),
        validSession({
          google_book_id: 'vol-1',
          title: 'Dune',
          end_page: 62,
          note: 'Good chapter',
        }),
      ),
    );
  });

  it('lets the owner read their session by id', async () => {
    await assertSucceeds(getDoc(doc(as(ALICE), 'sessions/alice-session')));
  });

  it('lets the owner list their sessions with where user_id == uid', async () => {
    await assertSucceeds(
      getDocs(query(collection(as(ALICE), 'sessions'), where('user_id', '==', ALICE))),
    );
  });

  it('lets the owner delete their session', async () => {
    await assertSucceeds(deleteDoc(doc(as(ALICE), 'sessions/alice-session')));
  });

  it('denies updating the owner\'s session, because the app never edits sessions', async () => {
    await assertFails(updateDoc(doc(as(ALICE), 'sessions/alice-session'), { pages: 30 }));
  });

  it('denies overwriting the owner\'s session with setDoc', async () => {
    await assertFails(setDoc(doc(as(ALICE), 'sessions/alice-session'), validSession()));
  });
});

describe('sessions: other users', () => {
  it("denies creating a session under another user's user_id", async () => {
    await assertFails(setDoc(doc(as(ALICE), 'sessions/new'), validSession({}, BOB)));
  });

  it("denies reading another user's session by id", async () => {
    await assertFails(getDoc(doc(as(ALICE), 'sessions/bob-session')));
  });

  it("denies listing another user's sessions", async () => {
    await assertFails(
      getDocs(query(collection(as(ALICE), 'sessions'), where('user_id', '==', BOB))),
    );
  });

  it('denies listing sessions without filtering by user_id', async () => {
    await assertFails(getDocs(collection(as(ALICE), 'sessions')));
  });

  it("denies deleting another user's session", async () => {
    await assertFails(deleteDoc(doc(as(ALICE), 'sessions/bob-session')));
  });
});

describe('sessions: invalid documents', () => {
  const s = (overrides) => validSession(overrides);
  denyCreate('session', 'sessions/new', ALICE, [
    ['an unknown field', s({ mood: 'happy' })],
    ['a missing user_id', s({ user_id: undefined })],
    ['a missing pages', s({ pages: undefined })],
    ['a missing read_on', s({ read_on: undefined })],
    ['a missing read_at', s({ read_at: undefined })],
    ['pages of 0', s({ pages: 0 })],
    ['pages over 99999', s({ pages: 100000 })],
    ['pages stored as a string', s({ pages: '20' })],
    ['fractional pages', s({ pages: 20.5 })],
    ['an end_page of 0', s({ end_page: 0 })],
    ['an end_page over 100000', s({ end_page: 100001 })],
    ['an end_page stored as a string', s({ end_page: '62' })],
    ['an empty read_on', s({ read_on: '' })],
    ['a 51-character read_on', s({ read_on: str(51) })],
    ['read_on as a number', s({ read_on: 20261202 })],
    ['read_at as a string', s({ read_at: '2026-12-02' })],
    ['an empty google_book_id', s({ google_book_id: '' })],
    ['a 101-character google_book_id', s({ google_book_id: str(101) })],
    ['an empty title', s({ title: '' })],
    ['a 501-character title', s({ title: str(501) })],
    ['an empty note', s({ note: '' })],
    ['a 501-character note', s({ note: str(501) })],
    ['a null note', s({ note: null })],
  ]);
});

describe('sessions: valid boundary documents', () => {
  const s = (overrides) => validSession(overrides);
  allowCreate('session', 'sessions/new', ALICE, [
    ['pages 1', s({ pages: 1 })],
    ['pages 99999', s({ pages: 99999 })],
    ['end_page 1', s({ end_page: 1 })],
    ['end_page 100000', s({ end_page: 100000 })],
    ['a 50-character read_on', s({ read_on: str(50) })],
    ['a 100-character google_book_id', s({ google_book_id: str(100) })],
    ['a 500-character title', s({ title: str(500) })],
    ['a 500-character note', s({ note: str(500) })],
  ]);
});

// Collections outside the rules

describe('paths the rules do not define', () => {
  // The rules store books and sessions as top-level collections filtered by user_id. There is no
  // users/{uid}/books or users/{uid}/sessions match, so those paths are denied even for the owner.
  it('denies creating a book under users/{uid}/books', async () => {
    await assertFails(setDoc(doc(as(ALICE), 'users/alice/books/new'), validBook()));
  });

  it('denies creating a session under users/{uid}/sessions', async () => {
    await assertFails(setDoc(doc(as(ALICE), 'users/alice/sessions/new'), validSession()));
  });

  it('denies writes to an undefined top-level collection', async () => {
    await assertFails(setDoc(doc(as(ALICE), 'notes/new'), { user_id: ALICE }));
  });
});

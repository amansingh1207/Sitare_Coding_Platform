-- Repairs imported problem text: wrong encoding, leftover markup, lost superscripts
-- (10^9 stored as 109), broken tables and lines wrapped mid-sentence.
-- Matches by slug, so it does nothing in a database without these problems.

UPDATE problems SET
    statement = 'The Sitare hackathon had n teams, numbered 1 to n. The judges lost the final scoresheet. All they have left are m scribbled notes, each saying “team a finished above team b.”

The organisers want to reconstruct the leaderboard: a full ranking of all n teams, with no ties, that agrees with every note. They need to know which of these is true:

the notes contradict each other, so no ranking is possible;
exactly one ranking fits the notes;
more than one ranking fits the notes.',
    updated_at = CURRENT_TIMESTAMP
WHERE slug = 'c-hackathon-leaderboard';

UPDATE problems SET
    input_format = 'The first line contains three integers R, C and c0 (1 ≤ R, C ≤ 200, 1 ≤ c0 ≤ 10⁹).

The second line contains two integers sr and sc (1 ≤ sr ≤ R, 1 ≤ sc ≤ C), Aarav''s starting cell, numbered from 1.

The next R lines each contain C integers, the auras a[i][j] (1 ≤ a[i][j] ≤ 10⁹). The starting cell is empty, so its value is always given as 0.',
    updated_at = CURRENT_TIMESTAMP
WHERE slug = 'd-networking-night';

UPDATE problems SET
    statement = 'The Sitare food fest is set up along the hillside behind the hostel. There are n food stalls, numbered from 1 to n, from the top of the hill to the bottom. Every stall has a tastiness score.

The stalls are connected by one-way paths. Every path goes downhill: from a stall with a smaller number to a stall with a bigger number. (Nobody wants to climb back up with a full plate!)

Your food trail works like this:

You start at stall 1 and eat there.

Then, if you like, you walk along a path to another stall and eat there too.

You can keep going like this, and you can stop at any stall you like.

Your score is the total tastiness of all the stalls where you ate. What is the highest score you can get?

Constraints

1 ≤ n ≤ 500

1 ≤ every tastiness ≤ 10⁶

0 ≤ length of paths ≤ 5000

In every pair [a, b]: 1 ≤ a < b ≤ n.

No path appears twice.',
    updated_at = CURRENT_TIMESTAMP
WHERE slug = 'c-fest-food-trail';

UPDATE problems SET
    statement = 'Part of Sitare''s campus is being renovated, so for now every corridor is one-way. There are n spots on campus, numbered from 1 to n, and some one-way corridors between them. Walking along a corridor takes a fixed number of minutes.

When the lunch bell rings, some students are at different spots on campus. Each of them immediately walks to the canteen, which is at spot c, using the fastest route they can. Students walk independently: they don''t wait for each other, and corridors never get crowded.

The mess starts serving lunch as soon as the last of these students arrives. How many minutes after the bell does lunch start?

Constraints

2 ≤ n ≤ 10⁴

1 ≤ length of corridors ≤ 5·10⁴

In every triple [u, v, t]: 1 ≤ u, v ≤ n, u ≠ v, and 1 ≤ t ≤ 1000.

There is at most one corridor from u to v. (There can also be a separate corridor from v to u.)

1 ≤ c ≤ n

1 ≤ length of students ≤ 10⁴

Every student can reach the canteen.',
    updated_at = CURRENT_TIMESTAMP
WHERE slug = 'd-lunch-bell';

UPDATE problems SET
    statement = 'Time limit: 2 seconds for Java, 6 seconds for Python. Memory limit: 1024 MB.

The national scholarship test has just been graded. Scores are published on a very fine scale, from 0 to 1 000 000 000. Before printing the results, the committee wants to know how close the two closest students came: the smallest difference between the scores of any two different students.

Given the scores of all n students, find that smallest difference.

Write a complete program. Read the entire test from standard input and print only the answer described below.

Constraints

2 ≤ n ≤ 200 000

0 ≤ every score ≤ 1 000 000 000',
    input_format = 'The first line contains one integer n, the number of students.

The second line contains n integers separated by single spaces: the scores.',
    updated_at = CURRENT_TIMESTAMP
WHERE slug = 'a-closest-scores';

UPDATE problems SET
    statement = 'Time limit: 2 seconds for Java, 6 seconds for Python. Memory limit: 1024 MB.

The scholarship committee is still studying the same test results. Committee members keep asking questions of the form “How many students scored between L and R?” There are a lot of questions, and you must answer all of them.

Write a complete program. Read the entire test from standard input and print only the answer described below.

Constraints

1 ≤ n ≤ 200 000

1 ≤ q ≤ 200 000

0 ≤ every score ≤ 1 000 000 000

0 ≤ L ≤ R ≤ 1 000 000 000',
    input_format = 'The first line contains two integers n and q.

The second line contains n integers separated by single spaces: the scores.

Each of the next q lines contains two integers L and R: one query.',
    output_format = 'q lines. Line i contains the answer to the i-th query.',
    updated_at = CURRENT_TIMESTAMP
WHERE slug = 'b-score-range-queries';

UPDATE problems SET
    statement = 'Time limit: 3 seconds for Java, 9 seconds for Python. Memory limit: 1024 MB.

There are n students on campus, numbered 0 to n − 1, and a list of m friendships.

Friendship works both ways: if a is a friend of b, then b is a friend of a.

Friend groups form through chains of friendships. If A is friends with B and B is friends with C, then A, B and C are all in the same group, even if A and C are not direct friends.

A student with no friends forms a group of their own, of size 1.

Find the size of the largest friend group.

Write a complete program. Read the entire test from standard input and print only the answer described below.

Constraints

1 ≤ n ≤ 200 000

0 ≤ m ≤ 200 000

0 ≤ a, b ≤ n − 1 and a ≠ b',
    input_format = 'The first line contains two integers n and m.

Each of the next m lines contains two integers a and b: a friendship.

If m = 0, the input is just the first line.',
    updated_at = CURRENT_TIMESTAMP
WHERE slug = 'c-friend-groups';

UPDATE problems SET
    statement = 'Time limit: 2 seconds for Java, 6 seconds for Python. Memory limit: 1024 MB.

The campus is a grid with n rows and m columns. Row 0 is the top row and column 0 is the leftmost column. Every cell is one of:

. an open path

# a trap. You can never step on it.

C the canteen, which is open. There is exactly one canteen.

A student starts at the hostel, the top-left cell (row 0, column 0). She must reach the exam hall, the bottom-right cell (row n − 1, column m − 1). At every step she moves one cell right or one cell down. On the way, she must pass through the canteen to grab a chai.

Count the number of different routes from the hostel to the exam hall that pass through the canteen and never step on a trap. This number can be huge, so give it modulo 1 000 000 007.

A route includes the hostel and exam-hall cells. If either of them is a trap, there are no routes, and the answer is 0.

The canteen may be the hostel cell or the exam-hall cell itself. Then every valid route passes through it.

Two routes are different if they visit a different sequence of cells.

Write a complete program. Read the entire test from standard input and print only the answer described below.

Constraints

1 ≤ n, m ≤ 500

The grid contains exactly one C.',
    input_format = 'The first line contains two integers n and m.

Each of the next n lines contains a string of m characters, each ., # or C: one row of the grid, from top to bottom.',
    updated_at = CURRENT_TIMESTAMP
WHERE slug = 'd-via-the-canteen';

UPDATE problems SET
    statement = 'You are given two strings s and t. Decide whether t is an anagram of s.

What is an anagram

A string t is an anagram of a string s if t can be formed by rearranging the letters of s, using every letter of s exactly once.

Equivalently, every letter appears the same number of times in s as in t.

From this definition:

Two anagrams always have the same length.

A string is an anagram of itself.

If t is an anagram of s, then s is also an anagram of t.

Examples:

• listen, silent: yes. Both contain e, i, l, n, s, t once each.
• aab, aba: yes. Both contain two a’s and one b.
• aab, abb: no. s has two a’s but t has only one.
• abc, abcd: no. t has an extra d.
• abc, abd: no. s has a c, t has a d instead.

Write a complete program. Read the entire test from standard input and print only the answer described below.

Constraints

1 ≤ length of s ≤ 1 000 000

1 ≤ length of t ≤ 1 000 000

s and t contain only lowercase English letters a to z.

The two lengths may be different.',
    updated_at = CURRENT_TIMESTAMP
WHERE slug = 'a-anagram-check';

UPDATE problems SET
    statement = 'You are given an array arr of n integers, sorted in non-decreasing order:

arr[0] ≤ arr[1] ≤ … ≤ arr[n − 1]

The same value may appear several times. Indexes start at 0.

You are also given q keys. For each key, find the largest index i such that arr[i] ≤ key. If every element of the array is greater than the key, the answer is −1.

When values repeat

Because you must return the largest such index, a repeated value is always answered with the index of its last copy.

For example, with arr = [2, 4, 4, 4, 7, 10]:

• key 4: answer 3. The elements ≤ 4 are at indexes 0, 1, 2, 3; the largest is 3 (not 1 or 2).
• key 5: answer 3. No element equals 5; the largest element ≤ 5 is the 4 at index 3.
• key 1: answer −1. Every element is greater than 1.

Write a complete program. Read the entire test from standard input and print only the answer described below.

Constraints

1 ≤ n ≤ 200 000

1 ≤ q ≤ 200 000

−1 000 000 000 ≤ arr[i] ≤ 1 000 000 000, and the array is sorted in non-decreasing order

−1 000 000 000 ≤ key ≤ 1 000 000 000',
    updated_at = CURRENT_TIMESTAMP
WHERE slug = 'b-floor-index';

UPDATE problems SET
    statement = 'The campus has n buildings, numbered 0 to n − 1, and m network cables. Each cable joins two buildings.

A cable works in both directions: if a cable joins a and b, data can go from a to b and from b to a.

Data can travel along a chain of cables, passing through other buildings on the way. If cables join A–B and B–C, then A can send data to C.

A building can always send data to itself, even if it has no cables.

You are given q questions. Each question names two buildings u and v and asks: can building u send data to building v?

Write a complete program. Read the entire test from standard input and print only the answer described below.

Constraints

1 ≤ n ≤ 200 000

0 ≤ m ≤ 200 000

1 ≤ q ≤ 200 000

0 ≤ a, b ≤ n − 1 and a ≠ b

0 ≤ u, v ≤ n − 1 (u and v may be equal)',
    updated_at = CURRENT_TIMESTAMP
WHERE slug = 'c-campus-network';

UPDATE problems SET
    statement = 'A city has n bus stops, numbered 0 to n − 1, and m one-way bus routes. A route u v w takes you from stop u to stop v and costs w coins. Some routes run a promotion and pay you cashback: their cost w is negative, and riding them gives you |w| coins.

You start at stop s.

A journey is a sequence of routes in which each route starts at the stop where the previous one ended. A journey may use the same stop or the same route any number of times.

The cost of a journey is the sum of the costs of its routes. The journey with no routes, from s to s itself, costs 0.

A negative cycle is a journey that starts and ends at the same stop and has a negative total cost.

If you can reach a negative cycle from s, you could ride it again and again and make the cost as small as you like, so there is no cheapest cost. In that case, report NEGATIVE CYCLE. A negative cycle that cannot be reached from s does not matter.

Otherwise, for every stop, find the minimum cost of a journey from s to that stop. If no journey from s reaches a stop, its answer is INF.

Write a complete program. Read the entire test from standard input and print only the answer described below.

Constraints

1 ≤ n ≤ 2 500

0 ≤ m ≤ 5 000

0 ≤ s ≤ n − 1

0 ≤ u, v ≤ n − 1

−1 000 000 000 ≤ w ≤ 1 000 000 000

Several routes may join the same two stops, and a route may start and end at the same stop (u = v).',
    updated_at = CURRENT_TIMESTAMP
WHERE slug = 'd-cashback-routes';

UPDATE problems SET
    statement = 'You are given n time intervals. Interval i starts at time sᵢ and ends at time eᵢ.

Overlapping intervals join into one busy block. Intervals that touch also join: if one interval ends at time t and another starts at the same time t, there is no gap between them, so they are part of the same block.

Find:

1. the number of busy blocks, and

2. the length of the longest busy block. A block from time x to time y has length y − x.

The intervals are not given in any particular order.

Write a complete program. Read the entire test from standard input and print only the answer described below.

Constraints

1 ≤ n ≤ 200 000

0 ≤ sᵢ < eᵢ ≤ 10⁹',
    input_format = 'The first line has one integer n.

Each of the next n lines has two integers sᵢ and eᵢ, separated by a space.',
    updated_at = CURRENT_TIMESTAMP
WHERE slug = 'a-busy-blocks';

UPDATE problems SET
    statement = 'There are n printers. Printer i is switched on at time sᵢ. After that, it prints one page every pᵢ seconds, without stopping. Before time sᵢ, it prints nothing. All printers work at the same time.

Find the minimum time T by which at least m pages have been printed in total.

Write a complete program. Read the entire test from standard input and print only the answer described below.

Constraints

1 ≤ n ≤ 200 000

1 ≤ m ≤ 10⁹

0 ≤ sᵢ ≤ 10⁹

1 ≤ pᵢ ≤ 10⁴',
    input_format = 'The first line has two integers n and m, separated by a space.

Each of the next n lines has two integers sᵢ and pᵢ, separated by a space.',
    output_format = 'Print one integer: the minimum time T.',
    updated_at = CURRENT_TIMESTAMP
WHERE slug = 'b-delayed-printers';

UPDATE problems SET
    statement = 'You are given an array of n integers and a window size k. For every contiguous window of exactly k elements, its spread is its maximum element minus its minimum element.

Find the largest spread over all windows.

Write a complete program. Read the entire test from standard input and print only the answer described below.

Constraints

1 ≤ k ≤ n ≤ 1 000 000

1 ≤ aᵢ ≤ 10⁹',
    input_format = 'The first line has two integers n and k, separated by a space.

The second line has n integers a₁, a₂, …, aₙ, separated by spaces.',
    output_format = 'Print one integer: the largest spread among all windows of size k.',
    updated_at = CURRENT_TIMESTAMP
WHERE slug = 'c-widest-window';

UPDATE problems SET
    statement = 'There are n tasks, numbered 1 to n, and m dependencies. A dependency "a b" means task a must be finished before task b can start.

Work happens in rounds. In each round, you may do any number of tasks at the same time, as long as every task you do has all its prerequisites finished in earlier rounds.

Find the minimum number of rounds needed to finish all tasks. If it is impossible to finish all tasks, print −1.

Write a complete program. Read the entire test from standard input and print only the answer described below.

Constraints

1 ≤ n ≤ 200 000

0 ≤ m ≤ 200 000

1 ≤ a, b ≤ n and a ≠ b

No dependency appears twice.',
    input_format = 'The first line has two integers n and m, separated by a space.

Each of the next m lines has two integers a and b, separated by a space.',
    output_format = 'Print one integer: the minimum number of rounds, or −1 if not all tasks can be finished.',
    updated_at = CURRENT_TIMESTAMP
WHERE slug = 'd-task-rounds';

UPDATE problems SET
    statement = 'The exam cell has to seat n batches of students in m exam halls.

What is the largest number of batches that can each be given a hall they fit in?

Batch i has sᵢ students, and hall j has cⱼ seats.

A hall can host at most one batch, and a batch needs a whole hall to itself.

A batch fits in a hall if the hall has at least as many seats as the batch has students. A hall with exactly as many seats as students is fine.

Write a complete program. Read the entire test from standard input and print only the answer described below.

Constraints

1 ≤ n ≤ 200 000

1 ≤ m ≤ 200 000

1 ≤ sᵢ, cⱼ ≤ 1 000 000 000',
    input_format = 'The first line contains two integers n and m.

The second line contains n integers s₁, …, sₙ: the batch sizes.

The third line contains m integers c₁, …, cₘ: the hall capacities.',
    updated_at = CURRENT_TIMESTAMP
WHERE slug = 'a-exam-halls';

UPDATE problems SET
    statement = 'A student''s attendance record covers n consecutive days. Each day is either P (present) or A (absent).

The student has k medical certificates. Each certificate excuses one absence, and each absence needs its own certificate.

A run is a block of consecutive days. Using at most k certificates, what is the length of the longest run in which every absence is excused? Excused days count towards the length of the run.

Write a complete program. Read the entire test from standard input and print only the answer described below.

Constraints

1 ≤ n ≤ 200 000

0 ≤ k ≤ n

The record contains only the letters P and A.',
    updated_at = CURRENT_TIMESTAMP
WHERE slug = 'b-medical-certificates';

UPDATE problems SET
    statement = 'The canteen records its profit at the end of every day; a loss is recorded as a negative number. After each day, the manager wants the median of all the values recorded so far.

The median of a list is its middle value once the list is sorted. When the list has an even number of values, there are two middle values: take the lower one. In other words, if the i values so far are sorted as v₁ ≤ v₂ ≤ … ≤ vᵢ, the median is the one at position ⌈i/2⌉.

Write a complete program. Read the entire test from standard input and print only the answer described below.

Constraints

1 ≤ n ≤ 500 000

−2 000 000 000 ≤ each value ≤ 2 000 000 000 (every value fits in a Java int)',
    updated_at = CURRENT_TIMESTAMP
WHERE slug = 'c-running-median';

UPDATE problems SET
    statement = 'You have an n × n chessboard. Some of its squares are damaged (#); the rest are usable (.).

Count the ways to place n queens on usable squares so that no two queens attack each other.

Two queens attack each other if they are in the same row, the same column, or on the same diagonal (in either direction).

A queen may not stand on a damaged square, but damaged squares do not stop attacks. Two queens in the same column or on the same diagonal attack each other even if damaged squares lie between them.

Two placements are different if some square has a queen in one of them and not in the other.

Write a complete program. Read the entire test from standard input and print only the answer described below.

Constraints

1 ≤ n ≤ 12',
    updated_at = CURRENT_TIMESTAMP
WHERE slug = 'd-damaged-board-queens';

UPDATE problems SET
    statement = 'You are given n integers. In one move, you may choose any element and increase it by 1. Elements can never be decreased.

Find the minimum number of moves needed to make all elements distinct.

Write a complete program. Read the entire test from standard input and print only the answer described below.

Constraints

1 ≤ n ≤ 200 000

1 ≤ aᵢ ≤ 10⁹',
    input_format = 'The first line has one integer n.

The second line has n integers a₁, a₂, …, aₙ, separated by spaces.',
    updated_at = CURRENT_TIMESTAMP
WHERE slug = 'a-make-them-distinct';

UPDATE problems SET
    statement = 'You are given a grid with n rows and m columns. Each cell is one of:

W: water (there is exactly one such cell),
.: dry land,
#: a wall.

Every minute, water spreads from each wet cell to its neighbouring land cells: up, down, left and right, but not diagonally. Water never enters a wall.

Find the number of minutes until every land cell is wet. If some land cell can never get wet, print −1. If the grid has no land cells at all, the answer is 0.

Write a complete program. Read the entire test from standard input and print only the answer described below.

Constraints

1 ≤ n, m ≤ 1000

The grid has exactly one W.',
    updated_at = CURRENT_TIMESTAMP
WHERE slug = 'c-flooding-the-grid';

UPDATE problems SET
    statement = 'You are given an array of n positive integers and q queries. Each query has a starting position l and a budget b.

For a query, start at position l. Take aₗ, then aₗ₊₁, then aₗ₊₂, and so on, in order, as long as the total taken stays at most b. Stop at the first element that would push the total over b, or at the end of the array.

For each query, print how many elements you take.

Write a complete program. Read the entire test from standard input and print only the answer described below.

Constraints

1 ≤ n, q ≤ 200 000

1 ≤ aᵢ ≤ 10⁹

1 ≤ l ≤ n

1 ≤ b ≤ 10¹⁵',
    input_format = 'The first line has two integers n and q, separated by a space.

The second line has n integers a₁, a₂, …, aₙ, separated by spaces.

Each of the next q lines has two integers l and b, separated by a space.',
    updated_at = CURRENT_TIMESTAMP
WHERE slug = 'd-how-far-can-you-go';

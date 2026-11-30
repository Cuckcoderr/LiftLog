# Estimated One-Rep Max (1RM) Calculation Logic

## 1. Input

For each exercise set, take two inputs:

- **Weight:** Weight lifted.
- **Repetitions:** Number of repetitions completed.

## 2. Repetition-to-Percentage Table

Use the following fixed percentage table to determine the estimated percentage of 1RM based on repetitions.

| Reps | 1RM % | Reps | 1RM % |
|---:|---:|---:|---:|
| 1 | 100% | 16 | 65% |
| 2 | 97% | 17 | 64% |
| 3 | 94% | 18 | 63% |
| 4 | 92% | 19 | 61% |
| 5 | 89% | 20 | 60% |
| 6 | 86% | 21 | 59% |
| 7 | 83% | 22 | 58% |
| 8 | 81% | 23 | 57% |
| 9 | 78% | 24 | 56% |
| 10 | 75% | 25 | 55% |
| 11 | 73% | 26 | 54% |
| 12 | 71% | 27 | 53% |
| 13 | 70% | 28 | 52% |
| 14 | 68% | 29 | 51% |
| 15 | 67% | 30 | 50% |

**Beyond 30 repetitions:**

For any repetition count greater than 30, the percentage remains fixed at **50%**.

Examples:
- 30 reps = 50%
- 31 reps = 50%
- 35 reps = 50%
- 50 reps = 50%

Do not decrease the percentage further or extrapolate the table beyond 30 repetitions.

## 3. Calculation Steps

1. Take the weight lifted and the number of repetitions completed in a set.
2. Identify the corresponding percentage from the repetition-to-percentage table.
3. If repetitions exceed 30, use 50%.
4. Convert the percentage into decimal form.
5. Divide the weight lifted by the decimal percentage.
6. The result is the estimated 1RM for that set.

**Formula:**

Estimated 1RM = Weight Lifted / (Percentage / 100)

## 4. Calculation Examples

| Weight | Reps | Percentage | Estimated 1RM |
|---:|---:|---:|---:|
| 75 kg | 10 | 75% | 100.00 kg |
| 100 kg | 5 | 89% | 112.36 kg |
| 60 kg | 8 | 81% | 74.07 kg |
| 40 kg | 20 | 60% | 66.67 kg |
| 40 kg | 30 | 50% | 80.00 kg |
| 40 kg | 40 | 50% | 80.00 kg |

## 5. Multiple Sets in a Workout

- Calculate the estimated 1RM independently for every set.
- Do not combine the weight or repetitions of different sets.
- Each set gets its own percentage based on its repetition count.
- If a single estimated 1RM value is required for the workout, select the highest estimated 1RM among all valid sets.

**Example:**

| Set | Weight | Reps | Percentage | Estimated 1RM |
|---:|---:|---:|---:|---:|
| 1 | 40 kg | 12 | 71% | 56.34 kg |
| 2 | 50 kg | 8 | 81% | 61.73 kg |
| 3 | 55 kg | 5 | 89% | 61.80 kg |
| 4 | 60 kg | 3 | 94% | 63.83 kg |

The workout's highest estimated 1RM is **63.83 kg**.

## 6. Precision and Display

- Retain full precision during calculations and comparisons.
- Round the final displayed result to two decimal places.
- Maintain the same weight unit as the input.
- Do not round intermediate calculations.

## 7. Input Validation

- Weight must be a positive number.
- Repetitions must be a positive whole number.
- Zero or negative repetitions are invalid.
- Fractional repetitions are invalid.
- Invalid inputs must not produce an estimated 1RM.

## 8. Important Rules

1. Use the specified lookup table instead of Epley, Brzycki, or other formulas.
2. Calculate each set independently.
3. Use 50% for every repetition count above 30.
4. Do not interpolate or extrapolate percentages.
5. Do not average set-level estimated 1RM values when determining the workout's highest estimate.
6. Treat the calculated value as an estimate, not a guaranteed actual lifting capacity.
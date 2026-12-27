## Devlog - 20-12-2026 - Refactoring Parse method

### Learnings Heading: Parse How to make it less brittle?

my initial implementation of parse works pretty well but 
when thinking about test cases I noticed there are cases we 
have not considered. The following cases need to be 
considered:

- what if price is zero? Or is negative? - both should be 
  rejected.
- junk values such as `1.2.3` `1a1` - this should be 
  rejected.
- We are using long. What if the price exceeds supported 
  representation? - this should be rejected.

I have created test cases for these so the challenge will 
be to refactor parse to ensure that we cover these cases.
### Next Steps:

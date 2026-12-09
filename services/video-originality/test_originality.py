import unittest
from originality import coverage, features, MAX_FRAMES

class CoverageTest(unittest.TestCase):
    def test_shared_frames(self):
        a = [(0, 90, 0), (2**256-1, 80, 1)]
        b = [(0, 90, 0)]
        self.assertEqual(coverage(a,b)["query_coverage"], .5)
        self.assertEqual(coverage(a,b)["reference_coverage"], 1)
    def test_low_quality_and_repetition(self):
        a = [(0, 1, 0), (1, 99, 1), (1, 99, 2)]
        b = [(1, 90, 0)]
        self.assertEqual(coverage(a,b)["query_distinct"], 1)
    def test_no_usable_frames(self):
        self.assertIsNone(coverage([], [(1,90,0)])["query_coverage"])
    def test_invalid_hash(self):
        with self.assertRaises(ValueError):
            features([{"hash":"wrong","quality":100,"timestamp":0}])
    def test_frame_cap(self):
        with self.assertRaises(ValueError):
            features([{}]*(MAX_FRAMES+1))
    def test_valid_hash(self):
        self.assertEqual(features([{"hash":"0"*64,"quality":100,"timestamp":0}]), [(0,100,0)])

if __name__ == "__main__":
    unittest.main()
